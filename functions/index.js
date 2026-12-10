/**
 * HomeAura Firebase Cloud Functions
 * Provides reliable backend scheduling and push notifications for:
 * - 1-hour service delivery deadline enforcement
 * - Automatic delivery complaint generation
 * - Immediate admin FCM push notifications even when the app is in background or closed
 * - Duplicate notification prevention
 */

const functions = require("firebase-functions");
const admin = require("firebase-admin");

admin.initializeApp();
const db = admin.firestore();

/**
 * Scheduled Cloud Function: Runs every 5 minutes.
 * Scans all active orders. If an order has not been confirmed delivered within 1 hour,
 * it marks the order as "NOT_DELIVERED_WITHIN_1_HOUR", creates an admin complaint,
 * and sends an FCM push notification to all admins subscribed to "admin_complaints".
 */
exports.checkDeliveryDeadlines = functions.pubsub
  .schedule("every 5 minutes")
  .onRun(async (context) => {
    const now = Date.now();
    console.log(`[checkDeliveryDeadlines] Running deadline check at ${new Date(now).toISOString()}`);

    try {
      // Find orders that are pending delivery and have not yet had a complaint created
      const unconfirmedOrders = await db.collection("orders")
        .where("delivered", "==", false)
        .where("complaintCreated", "==", false)
        .get();

      if (unconfirmedOrders.empty) {
        console.log("[checkDeliveryDeadlines] No unconfirmed orders found.");
        return null;
      }

      const batch = db.batch();
      const expiredOrders = [];

      unconfirmedOrders.forEach((doc) => {
        const data = doc.data();
        let deadlineMillis = data.expectedDeliveryDeadlineMillis;

        // Fallback calculation if deadlineMillis is missing
        if (!deadlineMillis) {
          if (data.orderTimeMillis) {
            deadlineMillis = data.orderTimeMillis + (60 * 60 * 1000);
          } else if (data.orderTimestamp && data.orderTimestamp.toDate) {
            deadlineMillis = data.orderTimestamp.toDate().getTime() + (60 * 60 * 1000);
          }
        }

        if (deadlineMillis && deadlineMillis <= now) {
          expiredOrders.push({ id: doc.id, ...data });

          // 1. Update order status
          const orderRef = db.collection("orders").document(doc.id);
          batch.set(orderRef, {
            deliveryStatus: "NOT_DELIVERED_WITHIN_1_HOUR",
            complaintCreated: true,
            updatedAt: admin.firestore.FieldValue.serverTimestamp()
          }, { merge: true });

          // Also update user's copy if present
          if (data.userId) {
            const userOrderRef = db.collection("orders").document(data.userId).collection("items").document(doc.id);
            batch.set(userOrderRef, {
              deliveryStatus: "NOT_DELIVERED_WITHIN_1_HOUR",
              complaintCreated: true,
              updatedAt: admin.firestore.FieldValue.serverTimestamp()
            }, { merge: true });
          }

          // 2. Create complaint document with deterministic ID (orderId) to prevent duplicates
          const complaintRef = db.collection("complaints").document(doc.id);
          batch.set(complaintRef, {
            complaintId: doc.id,
            orderId: doc.id,
            userId: data.userId || "",
            userName: data.userName || "Customer",
            userEmail: data.userEmail || "",
            userPhone: data.userPhone || "",
            userAddress: data.userAddress || "Address not provided",
            serviceName: data.serviceName || "Service",
            specifications: data.specifications || data.optionLabel || "",
            totalAmount: data.totalAmount || data.lineTotal || 0,
            orderTimeMillis: data.orderTimeMillis || now,
            deadlineMillis: deadlineMillis,
            reason: "Not delivered within 1 hour",
            status: "OPEN",
            createdAt: admin.firestore.FieldValue.serverTimestamp(),
            notified: true // Set true as we send notification right below
          }, { merge: true });
        }
      });

      if (expiredOrders.length === 0) {
        console.log("[checkDeliveryDeadlines] All unconfirmed orders are still within the 1-hour window.");
        return null;
      }

      await batch.commit();
      console.log(`[checkDeliveryDeadlines] Created complaints for ${expiredOrders.length} expired orders.`);

      // 3. Send Push Notifications to Admins
      for (const order of expiredOrders) {
        const payload = {
          topic: "admin_complaints",
          notification: {
            title: "⚠️ Delivery Complaint Alert",
            body: `Order #${order.id.substring(0, 6)} for ${order.userName || "Customer"} (${order.serviceName || "Service"}) was not delivered within 1 hour!`
          },
          data: {
            orderId: order.id,
            complaintId: order.id,
            type: "delivery_complaint",
            userName: order.userName || "",
            serviceName: order.serviceName || ""
          }
        };

        try {
          await admin.messaging().send(payload);
          console.log(`[checkDeliveryDeadlines] FCM notification sent for order ${order.id}`);
        } catch (fcmError) {
          console.error(`[checkDeliveryDeadlines] Error sending FCM for order ${order.id}:`, fcmError);
        }
      }

      return null;
    } catch (error) {
      console.error("[checkDeliveryDeadlines] Error running scheduled check:", error);
      return null;
    }
  });

/**
 * Firestore Trigger: When a new complaint document is created in "complaints/{complaintId}".
 * Ensures that if a complaint was registered via the client or API, an FCM notification
 * is sent to the admin if not already notified. Prevents duplicate notifications.
 */
exports.onComplaintCreated = functions.firestore
  .document("complaints/{complaintId}")
  .onCreate(async (snap, context) => {
    const complaint = snap.data();
    const complaintId = context.params.complaintId;

    // Check if already notified by the scheduled function
    if (complaint.notified === true) {
      console.log(`[onComplaintCreated] Complaint ${complaintId} was already notified. Skipping.`);
      return null;
    }

    const payload = {
      topic: "admin_complaints",
      notification: {
        title: "⚠️ Delivery Complaint Alert",
        body: `Order for ${complaint.userName || "Customer"} (${complaint.serviceName || "Service"}) was not delivered within 1 hour!`
      },
      data: {
        complaintId: complaintId,
        orderId: complaint.orderId || complaintId,
        type: "delivery_complaint"
      }
    };

    try {
      await admin.messaging().send(payload);
      // Mark as notified in Firestore to prevent duplicate notifications
      await snap.ref.set({ notified: true }, { merge: true });
      console.log(`[onComplaintCreated] FCM notification sent and marked as notified for complaint ${complaintId}`);
    } catch (err) {
      console.error(`[onComplaintCreated] Error sending notification:`, err);
    }

    return null;
  });

<div align="center">

# 🏡 HomeAura

<sub><em>Your one-stop platform for professional cleaning, gardening, and pest control.</em></sub>

</div>

HomeAura is a full-stack Android application that brings access to essential home services—including cleaning, pest control, and gardening—to your fingertips. Customers can browse a live service catalogue, book appointments, and rate their experiences, while admin can seamlessly manage services, users, and bookings.

<p align="center">
  <img src="https://img.shields.io/badge/Platform-Android-3DDC84?logo=android&logoColor=white" alt="Android" />
  <img src="https://img.shields.io/badge/Language-Java-orange" alt="Java" />
  <img src="https://img.shields.io/badge/Backend-Firebase-FFCA28?logo=firebase&logoColor=black" alt="Firebase" />
  <img src="https://img.shields.io/badge/Build-Gradle-02303A?logo=gradle" alt="Gradle" />
</p>

---

<a id="toc"></a>
## 📋 Table of Contents

- [Features](#features)
- [Tech Stack](#tech-stack)
- [Screenshots](#screenshots)
- [Project Structure](#project-structure)
- [Getting Started](#getting-started)
- [Firebase Setup](#firebase-setup)
- [Admin Panel](#admin-panel)
- [Academic Context](#academic-context)
- [License](#license)

---

<a id="features"></a>
## ✨ Features

### 👤 Customer App

- **Authentication** — Secure email/password login and signup with real-time validation for email, password strength, and phone number
- **Phone Number Uniqueness** — Transactional Firestore reservation ensures no two accounts share the same phone number
- **Dynamic Service Catalogue** — Three categories (Cleaning, Gardening, Pest Control) served dynamically from Firestore
- **Admin-Created Services** — New services added by admins appear instantly in the app without requiring an update
- **Smart Search** — Keyword-based search across all services from the home screen
- **Wishlist** — Save services for later, synced across devices via Firestore
- **Cart** — Cart with quantity controls and a transparent ₹25-per-item platform fee
- **Appointment Scheduling** — Date picker with four time slots; past slots are automatically disabled
- **Booking Flow** — Cart → Payment → Confirmation → My Orders
- **Location Intelligence** — GPS-based and manual location selection with a draggable map, search suggestions, and reverse geocoding
- **Profile Management** — View, edit, and manage profile details and saved address
- **Orders & Ratings** — Track scheduled and completed orders; rate completed services (1–5 stars) with written feedback
- **Push Notifications** — Firebase Cloud Messaging integration

### 👨‍💼 Admin Panel

- **Admin Dashboard** — Central hub with live stats for users, bookings, and services
- **User Management** — View and search all registered users; detailed profile view
- **Booking Management** — Sortable and filterable bookings table; per-booking detail view
- **Service Management** — Easily add, edit, deactivate, restore or delete services, with automatic checks to prevent duplicate listings.
- **Request Management** — Manage custom service requests and update their live status from Pending to Completed or Cancelled.
- **Role-Based Access** —  Restricts management tools to verified admin access through real-time permission checks.


---

<a id="tech-stack"></a>
## 🛠️ Tech Stack

| Category | Technology |
|---|---|
| Language | Java 11 |
| Platform | Android (minSdk 26, targetSdk 36) |
| UI | Material Design, AppCompat, ConstraintLayout, CardView |
| Authentication | Firebase Authentication |
| Database | Cloud Firestore |
| Notifications | Firebase Cloud Messaging |
| Backend Logic | Firebase Cloud Functions (Node.js 18) |
| Location Services | Google Play Services Location, Leaflet (WebView), Photon & Nominatim APIs |
| Build System | Gradle with Version Catalog (AGP 9.3.3) |

---

<a id="screenshots"></a>
## 📸 Screenshots

Screenshots are available in [`docs/screenshots/`](docs/screenshots/). Browse the folder to explore the complete user portal and admin dashboard.

---

<a id="project-structure"></a>
## 📁 Project Structure

```text
HomeAura/
├── app/
│   ├── src/main/
│   │   ├── java/com/example/homeaura/    # All Java source files
│   │   ├── res/                          # Layouts, drawables, values, mipmaps
│   │   └── AndroidManifest.xml
│   ├── src/test/                         # Unit tests
│   ├── src/androidTest/                  # Instrumented tests
│   ├── build.gradle.kts
│   └── google-services.json.example      # Template for Firebase config
├── functions/                            # Firebase Cloud Functions (Node.js)
│   ├── index.js
│   └── package.json
├── gradle/
│   ├── libs.versions.toml                # Dependency version catalog
│   └── wrapper/                          # Gradle wrapper (JAR + properties)
├── docs/
│   └── screenshots/                      
├── build.gradle.kts                      # Top-level build file
├── firebase.json                         # Firebase project config
├── firestore.rules                       # Firestore security rules
├── gradle.properties                     # Gradle build properties
├── settings.gradle.kts                   # Gradle settings
├── LICENSE                               # MIT License
└── README.md                             
```

---

<a id="getting-started"></a>
## 🚀 Getting Started

### Prerequisites

- Android Studio (latest stable)
- JDK 11
- A Firebase account (free tier works)

### Clone and Open

```bash
git clone https://github.com/saumyarathi/HomeAura.git
cd HomeAura
```

Open the project in Android Studio.

### Firebase Configuration

The `google-services.json` file is not included in this repository for security reasons. To run the project locally:

1. Create a Firebase project at [Firebase Console](https://console.firebase.google.com/)
2. Add an Android app with package name `com.example.homeaura`
3. Enable these services:
   - Authentication → Email/Password
   - Cloud Firestore
   - Cloud Messaging
4. Download your `google-services.json` from Firebase Console and place it in the `app/` directory
5. Deploy Firestore security rules:

```bash
firebase deploy --only firestore:rules
```

6. (Optional) Deploy Cloud Functions:

```bash
cd functions
npm install
firebase deploy --only functions
```

> **Template:** Use `app/google-services.json.example` as a reference. Replace all placeholder values with your own Firebase project values.

### Build and Run

```bash
./gradlew assembleDebug
```

Or open the project in Android Studio and click **Run ▶**.

> **Note:** Payment is simulated — the app uses a dummy payment flow for demonstration. No real payment gateway is integrated.

---

<a id="firebase-setup"></a>
## 🔥 Firebase Setup

The project uses the following Firestore collections:

| Collection | Purpose |
|---|---|
| `users` | User profiles (name, email, phone, address, role) |
| `users/{uid}/wishlist` | Per-user wishlist |
| `orders` | Bookings and order history |
| `services` | Dynamic service catalogue (admin-managed) |
| `phone_reservations` | Unique phone number reservations per account |
| `service_requests` | Custom service requests |
| `admin_tokens` | Admin FCM device tokens |
| `_meta` | Migration sentinel documents |

Security rules are in `firestore.rules`. Deploy them with:

```bash
firebase deploy --only firestore:rules
```

---

<a id="admin-panel"></a>
## 👨‍💼 Admin Panel

The app includes a built-in admin panel. Admin users are identified by `role: "admin"` in their Firestore user document.

To create an admin user:

1. Sign up normally through the app
2. In Firestore Console, go to the `users` collection → find your user document
3. Change `role` from `"user"` to `"admin"`
4. Log out and log back in — you will land on the Admin Dashboard

---

<a id="academic-context"></a>
## 🎓 Academic Context

This project was developed as part of the Mobile Application Development course (Academic Year 2026–27) at SVKM's NMIMS, Indore.

---

<a id="license"></a>
## 📄 License

This project is licensed under the MIT License — see the [LICENSE](LICENSE) file for details.
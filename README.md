# RiceCue 🌾
### A Mobile Application for Rice Leaf Disease Detection

RiceCue is a mobile application designed to help Filipino farmers detect rice leaf diseases using machine learning. By analyzing photos of rice leaves captured through a mobile device, the application provides fast disease identification and treatment recommendations based on the detected disease and its severity.

The machine learning model was trained to recognize six rice leaf classifications using the **EfficientNetB4 CNN architecture**, achieving an **F1 Score of 91.95%**.

---

## ✨ Features

### 📱 Mobile Application
- **AI-Powered Disease Detection** – Detects rice leaf diseases using photos captured through the mobile camera.
- **Six-Class Classification** – Identifies six rice leaf conditions, including five diseases and one healthy classification.
- **Instant Detection Results** – Provides disease identification and relevant information immediately after analysis.
- **Treatment Recommendations** – Offers treatment recommendations based on the detected disease and its severity.
- **Data Synchronization** – Syncs detection records with a web dashboard for monitoring rice disease trends across different barangays.

---

## 🛠️ Technology Stack

### Mobile Development
- Android Studio
- Java
- Firebase Authentication
- Firebase Cloud Firestore
- Firebase Cloud Storage

### Machine Learning
- TensorFlow
- Keras
- EfficientNetB4 CNN Architecture
- Keras ImageDataGenerator

### Version Control
- Git
- GitHub

---

## 🦠 Disease Classifications

RiceCue's machine learning model is trained to identify the following six rice leaf classifications:

| Classification | Description |
|---|---|
| Bacterial Leaf Blight | A bacterial disease that causes yellowing and drying of rice leaves. |
| Rice Blast | A fungal disease that produces diamond-shaped lesions on rice leaves. |
| Sheath Blight | A fungal disease that affects the leaf sheaths and can spread to other plant parts. |
| Tungro | A viral disease that causes leaf discoloration and stunted plant growth. |
| Brown Spot | A fungal disease characterized by brown spots on rice leaves. |
| Healthy | Identifies rice leaves without visible disease symptoms. |

---

## 📊 Model Performance

The EfficientNetB4-based classification model achieved the following performance:

| Metric | Result |
|---|---|
| F1 Score | **91.95%** |
| Model Architecture | EfficientNetB4 CNN |
| Number of Classes | 6 |

---

## 🚀 Installation and Setup

Follow these steps to set up and run the RiceCue mobile application locally.

### Prerequisites
- Android Studio
- Java Development Kit (JDK)
- A Firebase account
- Android Emulator or a physical Android device

### Steps

**1. Clone the repository**

```bash
git clone https://github.com/RiceCue/app_ricecue.git
```

**2. Open the project**

Open the cloned repository using Android Studio.

**3. Configure Firebase**

- Create or use your own Firebase project.
- Register your Android application in Firebase.
- Download the `google-services.json` configuration file.
- Place the file in the app-level directory of the project.
- Enable the required Firebase services.

**4. Build and run the application**

Connect an Android device or launch an emulator, then build and run the project using Android Studio.

---

## 🏫 Academic Context

**Project Type:** Capstone Project  
**Degree Program:** Bachelor of Science in Information Technology (BSIT)  
**Institution:** Southern Luzon State University  
**Campus:** Lucban, Quezon  
**Academic Year:** 2025–2026

---

*RiceCue — Supporting Filipino farmers through accessible machine learning technology. 🌾*

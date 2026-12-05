
# ⚡ Smart Electricity Consumption Monitoring System

**A Java-based electricity monitoring system built around Parallel and Distributed Computing concepts.**

![Java](https://img.shields.io/badge/Java-ED8B00?style=for-the-badge&logo=openjdk&logoColor=white)
![Maven](https://img.shields.io/badge/Maven-C71A36?style=for-the-badge&logo=apachemaven&logoColor=white)
![SQLite](https://img.shields.io/badge/SQLite-003B57?style=for-the-badge&logo=sqlite&logoColor=white)
![PDC Project](https://img.shields.io/badge/Academic_Project-PDC-blue?style=for-the-badge)

[Repository](https://github.com/Ubaidraheem/Smart-Electricity-Monitoring-System) • [Project Report](docs/Smart-Electricity-Monitoring-Report.pdf)

---

## 📌 Overview

The **Smart Electricity Consumption Monitoring System** is a Java-based application developed to simulate and monitor electricity consumption while demonstrating concepts from **Parallel and Distributed Computing (PDC)**.

The application brings together consumption monitoring, data simulation, task management, worker coordination, performance experimentation, and analytics through a unified interface.

It provides an environment for observing how computational tasks can be managed and processed, while presenting electricity-related data in an organized and understandable way.

## ✨ Key Features

| Module | Description |
| :--- | :--- |
| 📊 **Overview** | Central dashboard for accessing the system and viewing its main information. |
| ⚡ **Live Monitor** | Monitor electricity consumption through the application. |
| 🔄 **Data Simulation** | Generate simulated electricity-consumption data. |
| 📋 **Task Management** | Manage computational tasks within the system. |
| 👷 **Workers** | View and manage the system's worker components. |
| 🚀 **Performance Lab** | Experiment with and observe processing performance. |
| 🕘 **Run History** | Review previous execution records. |
| 📈 **Electricity Analytics** | Explore electricity-consumption data and analytics. |

---

## 🖥️ Application Showcase

### 01 — Overview Dashboard

![Overview Dashboard](screenshots/01-dashboard.png)

### 02 — Live Monitor

![Live Monitor](screenshots/02-live-monitor.png)

### 03 — Data Simulation

![Data Simulation](screenshots/03-data-simulation.png)

### 04 — Task Management

![Task Management](screenshots/04-task-management.png)

### 05 — Workers

![Workers](screenshots/05-workers.png)

### 06 — Performance Lab

![Performance Lab](screenshots/06-performance-lab.png)

### 07 — Run History

![Run History](screenshots/07-run-history.png)

### 08 — Electricity Analytics

![Electricity Analytics](screenshots/08-analytics.png)

---

## 🏗️ System Workflow

The following diagram provides a high-level representation of the system's functional workflow.

```mermaid
flowchart TD
    A["Smart Electricity Monitoring System"]

    A --> B["Overview Dashboard"]
    A --> C["Live Monitor"]
    A --> D["Data Simulation"]

    D --> E["Task Management"]
    E --> F["Worker Processing"]

    F --> G["Performance Lab"]
    F --> H["Run History"]

    C --> I["Electricity Analytics"]
    H --> I
```

## 🧠 Parallel and Distributed Computing Concepts

The project explores several concepts associated with Parallel and Distributed Computing:

- **Task Management:** Organizing computational work into manageable tasks.
- **Worker-Based Processing:** Using worker components to handle assigned work.
- **Parallel Processing:** Exploring the execution of computational work through parallelism.
- **Performance Analysis:** Observing processing performance through the Performance Lab.
- **Execution History:** Maintaining records of system runs for review.

## 🛠️ Technology Stack

| Technology | Purpose |
| :--- | :--- |
| Java | Core application development |
| Apache Maven | Project and dependency management |
| SQLite | Local database storage |

---

## 🚀 Getting Started

### Prerequisites

Make sure you have the following installed:

- Java Development Kit (JDK)
- Apache Maven
- Git

### 1. Clone the repository

```bash
git clone https://github.com/Ubaidraheem/Smart-Electricity-Monitoring-System.git
```

### 2. Navigate to the project directory

```bash
cd Smart-Electricity-Monitoring-System
```

### 3. Build the project

```bash
mvn clean package
```

### 4. Run the application

Open the project in your preferred Java IDE and run the application's main class.

---

## 📂 Project Structure

```text
Smart-Electricity-Monitoring-System/
│
├── src/
│   └── main/
│       ├── java/
│       └── resources/
│
├── docs/
│   └── Smart-Electricity-Monitoring-Report.pdf
│
├── screenshots/
│   ├── 01-dashboard.png
│   ├── 02-live-monitor.png
│   ├── 03-data-simulation.png
│   ├── 04-task-management.png
│   ├── 05-workers.png
│   ├── 06-performance-lab.png
│   ├── 07-run-history.png
│   └── 08-analytics.png
│
├── pom.xml
├── README.md
└── .gitignore
```

## 📄 Project Documentation

For a more detailed explanation of the system, its design, implementation, and academic concepts, refer to the project report.

📘 **[View Full Project Report (PDF)](docs/Smart-Electricity-Monitoring-Report.pdf)**

---

## 🎓 Academic Project

Developed as part of the **Parallel and Distributed Computing (PDC)** coursework.

This project demonstrates the practical application of Java programming and computing concepts through an electricity consumption monitoring system.

---

**⚡ Smart Electricity Consumption Monitoring System**

Built with Java.

[GitHub Profile](https://github.com/Ubaidraheem)

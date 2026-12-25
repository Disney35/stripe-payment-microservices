# 💳 Stripe Payment Microservices

### 🚀 Secure, Scalable & Reliable Payment Processing Using Java Spring Boot

A microservices-based payment integration project built using **Java, Spring Boot, Spring Cloud, Stripe API, MySQL, Docker, and REST APIs**.

This project demonstrates how to build a distributed payment processing system with independent microservices for payment validation, Stripe integration, transaction processing, service discovery, and centralized configuration.

---

## 📌 Project Overview

The Stripe Payment Microservices project provides an organized and scalable architecture for handling online payments through Stripe Checkout.

Each microservice performs a specific responsibility and communicates with other services through REST APIs.

### 🎯 Main Objectives

- Build a scalable microservices architecture.
- Integrate Stripe Checkout for online payments.
- Validate payment requests before processing.
- Handle Stripe webhook notifications securely.
- Track payment transaction statuses.
- Store payment and webhook information in MySQL.
- Implement service discovery using Netflix Eureka.
- Manage configurations centrally using Spring Cloud Config.

---

## 🏗️ Microservices Architecture

This project contains six main modules:

| Microservice | Port | Responsibility |
|---|---:|---|
| Eureka Service Registry | 8761 | Service registration and discovery |
| Payment Config Server | 8888 | Centralized configuration management |
| Payment Validation Service | 8081 | Validates incoming payment requests |
| Stripe Provider Service | 8083 | Integrates with Stripe Checkout APIs |
| Payment Processing Service | 8084 | Processes payment updates and transactions |
| Payment Config Properties | — | Stores externalized service configurations |

### 🔍 Microservice Responsibilities

**1. Eureka Service Registry**
- Registers available microservices.
- Helps services discover one another.
- Provides a centralized service registry.

**2. Payment Config Server**
- Provides centralized application configuration.
- Loads configuration for different microservices.
- Supports environment-specific configuration.

**3. Payment Validation Service**
- Accepts payment requests.
- Performs payment and business validations.
- Checks duplicate transactions and payment attempt thresholds.
- Communicates with the Stripe Provider Service.

**4. Stripe Provider Service**
- Integrates with Stripe APIs.
- Creates Stripe Checkout Sessions.
- Handles Stripe success and cancel redirects.
- Receives Stripe webhook notifications.
- Verifies webhook signatures.

**5. Payment Processing Service**
- Processes payment status updates.
- Maintains payment transaction records.
- Stores webhook event information.
- Supports webhook idempotency to prevent duplicate event processing.

**6. Payment Config Properties**
- Maintains external configuration files.
- Organizes configuration for different environments.
- Allows the Config Server to load service configurations.

---

## 🔄 Payment Processing Workflow

The following flow explains how a payment moves through the system.

```text
          👤 Customer
               |
               v
       📩 Payment Request
               |
               v
   💳 Payment Validation Service
               |
       Validate Request
               |
               v
    🔗 Stripe Provider Service
               |
       Create Checkout Session
               |
               v
       🌐 Stripe Checkout
               |
       Customer Pays
               |
               v
       📬 Stripe Webhook
               |
       Verify Signature
               |
               v
    ⚙️ Payment Processing Service
               |
       Update Transaction
               |
               v
          🗄️ MySQL
```

### Payment Workflow Explanation

1. Customer initiates a payment request.
2. Payment Validation Service validates the incoming request.
3. The validated request is sent to the Stripe Provider Service.
4. Stripe Provider Service creates a Checkout Session.
5. Customer completes payment using Stripe Checkout.
6. Stripe sends a webhook notification to the application.
7. The application verifies the webhook signature.
8. Payment Processing Service handles the payment update.
9. Transaction and webhook information are stored in MySQL.

---

## 🛠️ Technologies & Tools Used

### 💻 Backend Development

| Technology | Usage |
|---|---|
| Java | Main programming language |
| Spring Boot | Building independent microservices |
| Spring Cloud | Microservices infrastructure |
| Spring Cloud Config | Centralized configuration |
| Netflix Eureka | Service discovery |
| REST APIs | Communication between services |
| Maven | Dependency management and project build |

### 💳 Payment Integration

| Technology | Usage |
|---|---|
| Stripe API | Online payment integration |
| Stripe Checkout | Hosted payment checkout |
| Stripe Webhooks | Payment event notifications |
| Webhook Signature Verification | Verifying webhook authenticity |

### 🗄️ Database & Caching

| Technology | Usage |
|---|---|
| MySQL | Persistent storage for payment transactions |
| MySQL Workbench | Database administration and SQL queries |
| Redis | Caching support |

### 🧪 Testing & Development Tools

| Tool | Usage |
|---|---|
| Postman | Testing REST APIs and payment endpoints |
| JUnit | Unit testing |
| Mockito | Mocking dependencies during tests |
| Eclipse IDE | Java development and debugging |
| Docker | Containerization and application deployment |

---

## 📂 Project Structure

```text
stripe-payment-microservices/
│
├── eureka-service-registry/
│   └── Service Discovery
│
├── payment-config-properties/
│   └── External Configuration Files
│
├── payment-config-server/
│   └── Centralized Configuration Server
│
├── payment-processing-service/
│   └── Payment Processing and Webhooks
│
├── payment-validation-service/
│   └── Payment Validation and Business Logic
│
├── stripe-provider-service/
│   └── Stripe Checkout and Integration
│
├── pom.xml
│
├── .gitignore
│
└── README.md
```

---

## ⚙️ Prerequisites

Install the following tools before running the application:

- ☕ Java JDK
- 📦 Apache Maven
- 🗄️ MySQL Server
- 🛠️ MySQL Workbench
- 🐳 Docker
- 🔗 Postman
- 💻 Eclipse IDE 
- 💳 Stripe Developer Account

---

## 🚀 Getting Started

### 1️⃣ Clone the Repository

```bash
git clone https://github.com/Disney35/stripe-payment-microservices.git
```

### 2️⃣ Navigate to the Project

```bash
cd stripe-payment-microservices
```

### 3️⃣ Configure MySQL

- Start your MySQL Server.
- Create the required database.
- Configure database connection properties.
- Ensure the database credentials are correct.

### 4️⃣ Configure Stripe

- Create or access your Stripe Developer Account.
- Obtain the required Stripe API credentials.
- Configure Stripe API keys securely.
- Configure the webhook endpoint and signing secret.

⚠️ Never upload real API keys, database passwords, or webhook secrets to GitHub.

### 5️⃣ Build the Project

Run the following command from the root directory:

```bash
mvn clean install
```

### 6️⃣ Start the Microservices

Start the services in the following order:

1. Eureka Service Registry
2. Payment Config Server
3. Payment Validation Service
4. Stripe Provider Service
5. Payment Processing Service

Ensure that the required database and external configuration are available before starting the application.

---

## 🌐 Service URLs

| Service | Local URL |
|---|---|
| Eureka Dashboard | http://localhost:8761 |
| Config Server | http://localhost:8888 |
| Payment Validation | http://localhost:8081 |
| Stripe Provider | http://localhost:8083 |
| Payment Processing | http://localhost:8084 |

---

## 🧪 API Testing with Postman

Postman is used to test and verify the REST API endpoints.

Testing activities include:

- Sending payment requests.
- Validating request parameters.
- Testing payment creation.
- Verifying API responses.
- Testing payment success and cancellation flows.
- Checking payment status updates.
- Testing webhook-related functionality.

---

## 🐳 Docker

Docker is included in the development toolset for containerization.

It can be used to:

- Package applications into containers.
- Create consistent development environments.
- Simplify application deployment.
- Run supporting services in containers.

---

## 🔐 Security & Reliability

The project incorporates important payment-processing practices:

- Stripe webhook signature verification.
- Payment request validation.
- Duplicate transaction validation.
- Webhook idempotency.
- Environment-specific configuration.
- Secure credential management.
- Persistent transaction records.

---

## 💡 Key Learning Outcomes

Through this project, I gained practical experience in:

- Developing Java Spring Boot applications.
- Designing microservices architecture.
- Implementing REST API integrations.
- Integrating third-party payment gateways.
- Working with Stripe Checkout and webhooks.
- Implementing service discovery with Eureka.
- Managing configurations with Spring Cloud Config.
- Working with MySQL and Redis.
- Testing APIs using Postman.
- Containerization concepts using Docker.
- Writing unit tests using JUnit and Mockito.

---

### 🚀 Built with Java, Spring Boot & Stripe

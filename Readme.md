## Project Overview
A robust Spring Boot microservice with Redis-based guardrails, concurrent request handling, and event-driven notifications.

##  Prerequisites
- Java 17
- Docker & Docker Compose
- Maven 3.8+
- Postman (for testing)
- Git

##  Quick Start

### Step 1: Clone and Setup
```bash
# Create project directory
mkdir spring-boot-assignment
cd spring-boot-assignment
 
# Start PostgreSQL and Redis using Docker
docker-compose up -d
```
### Step 2: Build and Run
```bash
# Build the project
mvn clean install
 
# Run the application
mvn spring-boot:run
```
### Step 3: Test the APIs
The application will run on `http://localhost:8080`

Import the `postman_collection.json` into Postman and start testing!
 
---

##  Docker Setup

The `docker-compose.yml` provides:
- PostgreSQL 15 on port 5432
- Redis 7 on port 6379
- Persistent volumes for data
---
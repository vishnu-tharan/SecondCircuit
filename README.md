# SecondCircuit

SecondCircuit is a web platform for arranging the collection, repair, reuse and recycling of unwanted electronics. The application is designed for individuals and recycling centers in Sri Lanka.

Phase 1 provides the homepage, the Spring Boot backend and a MongoDB readiness endpoint. The homepage displays the result of the live readiness check.

## Requirements

- JDK 21. Set `JAVA_HOME` to the JDK 21 directory.
- Node.js 22.12 or later on the 22.x release line, or a compatible later LTS version, with npm.
- MongoDB Community Server running locally, or a MongoDB Atlas connection string.

The Maven Wrapper downloads Maven on first use. MongoDB is reached through `MONGODB_URI`. If the variable is unset, the backend uses `mongodb://127.0.0.1:27017/secondcircuit` with short timeouts. Keep any connection string containing credentials in your terminal environment.

## Run in development

Open two PowerShell terminals at the project root. In the first, start Spring Boot:

```powershell
cd backend
.\mvnw.cmd -version
.\mvnw.cmd spring-boot:run
```

In the second, start the React frontend:

```powershell
cd frontend
npm.cmd ci
npm.cmd run dev
```

Open [http://localhost:5173](http://localhost:5173). Vite sends `/api` requests to Spring Boot on port `8080`. macOS and Linux users can run `./mvnw` and `npm` in place of `.\mvnw.cmd` and `npm.cmd`.

## Verify the setup

```powershell
Invoke-RestMethod http://localhost:5173/api/health
```

The endpoint runs a MongoDB ping. It returns `200` with `status` and `mongodb` both set to `UP` when the database responds. If MongoDB is unavailable, it returns `503` with both values set to `DOWN`.

Run the backend tests from the `backend` directory with `.\mvnw.cmd test`.

## Package the application

From the project root, build React first so Maven can include its output:

```powershell
cd frontend
npm.cmd ci
npm.cmd run build
cd ../backend
.\mvnw.cmd clean package
java -jar target/secondcircuit-0.1.0-SNAPSHOT.jar
```

Open [http://localhost:8080](http://localhost:8080). Spring Boot serves the built homepage and API from the same address.

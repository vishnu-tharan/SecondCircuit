# SecondCircuit

SecondCircuit is a web platform for arranging the collection, repair, reuse and recycling of unwanted electronics. The application is designed for individuals and recycling centers in Sri Lanka.

Phase 1 provides the homepage, the Spring Boot backend and a MongoDB readiness endpoint. The homepage displays the result of the live readiness check.

Phase 2 adds public registration, session sign-in and sign-out, a dashboard for each role, and profile editing. Public registration creates a regular user account.

Phase 3 adds a responsive homepage, device categories, an About page, and a public recycling guide with links to Sri Lanka’s Central Environmental Authority and battery safety guidance. The homepage photo is by [Fotografia Lui Vlad on Pexels](https://www.pexels.com/photo/smartphone-repair-tools-on-a-workbench-31862953/).

Phase 4 lets a regular user submit one recycling center application and track its status. Open **Center application** from the account navigation. Fill in the center details and select at least one accepted device category, one service, and one collection method. The application is saved as **Pending review**.

Phase 5 adds **Recycling centers** and **Users** to the administrator dashboard. Administrators can approve, reject, or suspend a center, search accounts by name or email, and change account activation. Rejection requires a reason that the applicant can see. An administrator keeps their own account active to preserve access.

Phase 6 adds the public **Recycling centers** directory at `/centers`. Visitors can search by center name, district, town, device category, and collection method. An active, approved center has a details page with its address, public contact details, opening hours, and services. Directory approval reflects SecondCircuit’s review.

Phase 7 lets users choose an approved center and request pickup or drop-off for multiple devices. Select **Start a collection request** on a center's details page or **New request** under **My requests**. Review your entries before submitting. The request details show the reference, status, devices, and activity. You can cancel your own pending or accepted request there.

Phase 8 adds **Center requests** for recycling center staff. Open an incoming request to accept it or reject it with a reason. Once accepted, confirm a pickup or drop-off date and add any center instructions. Users can see the confirmed date and instructions under **My requests**. Staff can cancel a scheduled handover after coordinating with the user and recording a reason. A suspended center can resolve pending or scheduled requests through rejection or coordinated cancellation.

Phase 9 adds receipt and processing to **Center requests**. Record each device's actual quantity and measured weight at handover, and explain any quantity difference. Start processing to save one or more outcomes for each received device entry. The total outcome quantity must cover every received item before completion, and the total outcome weight for each entry must stay within its measured weight. Completed records remain available to the requester and assigned center staff.

Phase 10 adds role-based **Dashboard** statistics, **My contribution**, and public community impact totals. Received quantities and measured weights include confirmed handovers. Outcome totals come from completed requests. Confirmed recycled weight uses the measured weights recorded against recycling outcomes. Transfers for treatment appear separately in contribution totals.

Phase 11 adds paginated request search by reference number or center name, filters by status and submission date in Sri Lanka, and a request history with status changes. Administrators can review requests and processing outcomes from **Collection requests**.

API clients include a UUID in the `Idempotency-Key` header on `POST /api/requests`. Reuse that key when retrying the same submission. Use a new key for a different request.

To include the MongoDB workflow test, set `MONGODB_TEST_URI` to a separate test database named `secondcircuit_test` before running Maven tests. The test uses and removes its own fixtures.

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

## Accounts and administrator setup

Open `/register` to create a regular account. Sign in at `/sign-in`. The dashboard and profile require an active session. Passwords must have at least 10 characters and fit within BCrypt's 72-byte limit.

To create the first administrator, set `ADMIN_EMAIL` and `ADMIN_PASSWORD` in the backend process environment and start the application with MongoDB running. After the account is created, remove both bootstrap variables. Subsequent starts preserve the existing administrator. Use `SESSION_COOKIE_SECURE=true` when serving the app over HTTPS.

The browser uses an HTTP-only session cookie. Sessions expire after 30 minutes of inactivity. For API clients, fetch `GET /api/auth/csrf` and submit its token in the returned header name with write requests. Fetch a fresh token after sign-in or sign-out. `POST /login` takes form-encoded `email` and `password`. Profile changes use `PUT /api/users/profile`.

## Center verification and contact updates

After approval, the applicant can select **Refresh status** or sign in again to open **Center profile**. Staff can update the center’s contact person, email, phone and opening hours. Changes to the center address, accepted categories, services, collection methods and authorization information require administrator review.

An **Approval incomplete** entry records a decision waiting for the operator access update. Select **Complete approval** to retry the update. The center becomes active once operator access is ready.

Suspension makes the center profile read-only for staff. In the collection workflow, the administrator reviews outstanding requests with the operator. Coordinate cancellation of scheduled handovers with users and finish recording outcomes for devices already received.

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

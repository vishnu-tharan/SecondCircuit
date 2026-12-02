# SecondCircuit

SecondCircuit helps people in Sri Lanka hand over unwanted electronics for repair, reuse or recycling. People can find a recycling center, arrange a pickup or drop-off and track what happens to each device. Centers record the handover and processing outcomes, and administrators review center applications and collection activity.

**Live demo:** [https://secondcircuit.onrender.com](https://secondcircuit.onrender.com/) *(hosted on Render's free tier, so the first visit after inactivity may take 30–50 seconds to wake up).*

## What you can do

| Role | Main actions |
| --- | --- |
| Visitor | Search approved, active centers by name, district, town, device category or collection method. View center details, the recycling guide and community impact totals. |
| User | Register, edit your profile, change your password, apply to operate a center, submit pickup or drop-off requests, track each request and view your personal contribution. |
| Center staff | Maintain public contact details and opening hours. Review assigned requests, confirm handovers, record measured weights and log processing outcomes. |
| Administrator | Approve, reject, suspend or reactivate centers, manage account activation and review all requests and their outcomes. |

## Run locally

You need JDK 21, Node.js 22.12 or later with npm, and access to MongoDB Community Server or a MongoDB Atlas database. Set `JAVA_HOME` to your JDK 21 directory. The Maven Wrapper downloads Maven on first use.

Clone the repository and open the project directory.

```powershell
git clone https://github.com/vishnu-tharan/SecondCircuit.git
cd SecondCircuit
```

Start MongoDB first. For a local server on port `27017`, SecondCircuit uses the `secondcircuit` database by default. If you use a different server or database, set `MONGODB_URI` in the backend terminal before starting the app.

In the first PowerShell terminal, run the backend from the repository root.

```powershell
cd backend
.\mvnw.cmd -version
.\mvnw.cmd spring-boot:run
```

In a second PowerShell terminal, run the frontend from the repository root.

```powershell
cd frontend
npm.cmd ci
npm.cmd run dev
```

Open [http://localhost:5173](http://localhost:5173). Vite forwards `/api`, `/login` and `/logout` to Spring Boot on port `8080`. On Linux and macOS, use `./mvnw` and `npm` in place of `.\mvnw.cmd` and `npm.cmd`.

Check the connection through the frontend proxy.

```powershell
Invoke-RestMethod http://localhost:5173/api/health
```

The health endpoint returns HTTP `200` with `status` and `mongodb` set to `UP` when the database responds. HTTP `503` with `DOWN` means the backend could not reach MongoDB. Check that MongoDB is running and that `MONGODB_URI` points to the intended database.

### Environment variables

| Variable | Purpose |
| --- | --- |
| `MONGODB_URI` | Application database connection string. Defaults to `mongodb://127.0.0.1:27017/secondcircuit` with short connection timeouts. |
| `ADMIN_EMAIL` | Email for the first administrator. Use it together with `ADMIN_PASSWORD`. |
| `ADMIN_PASSWORD` | Password for the first administrator. Requires at least 10 characters and at most 72 UTF-8 bytes. |
| `SESSION_COOKIE_SECURE` | Set to `true` when serving the app over HTTPS. Defaults to `false` for local HTTP. |
| `FORWARD_HEADERS_STRATEGY` | Set to `framework` when running behind a reverse proxy (such as Render). Defaults to `none`. |
| `GEMINI_API_KEY` | Optional Google Gemini API key for the Smart Device Helper on the New Request form. Falls back to a built-in estimator when omitted. |
| `MONGODB_TEST_URI` | Optional connection string for the workflow integration test. It must select a separate database called `secondcircuit_test`. |

Keep credentials in your terminal environment. For example, to create the first administrator, run the following from the `backend` directory with MongoDB running.

```powershell
$env:ADMIN_EMAIL = Read-Host 'Administrator email'
$adminPassword = Read-Host 'Administrator password' -AsSecureString
$env:ADMIN_PASSWORD = [System.Net.NetworkCredential]::new('', $adminPassword).Password
Remove-Variable adminPassword
.\mvnw.cmd spring-boot:run
```

Sign in at `/sign-in` to confirm the account works. After stopping the backend, clear both bootstrap variables with `Remove-Item Env:ADMIN_EMAIL, Env:ADMIN_PASSWORD` and restart normally. The administrator account remains in MongoDB. Public registration at `/register` creates a regular user account.

## Collection workflow

1. **Verify a center.** A user submits **Center application** with its address, accepted device categories, services and available collection methods. An administrator reviews it under **Recycling centers**. A rejection reason is visible to the applicant. After approval, the applicant can select **Refresh status** or sign in again to open **Center profile**. If the review shows **Approval incomplete**, the administrator can select **Complete approval** to finish granting operator access.
2. **Request a handover.** A user selects an approved center, adds one or more device entries and chooses pickup or drop-off. After submitting, the user can find the reference number, current status and activity under **My requests**. Search by reference or center and filter by status or submission dates in Sri Lanka.
3. **Schedule the collection.** Staff open **Center requests**, accept the request and confirm a date and any instructions. Staff can reject a pending request with a reason. The requester can cancel a pending or accepted request. After scheduling, the requester contacts the center to coordinate cancellation and staff record the reason. A suspended center retains access to resolve pending or scheduled requests and to record outcomes for items already received.
4. **Record receipt and outcomes.** Staff confirm the actual quantities and measured weights at handover, explaining any quantity differences. During processing, staff can record repair, reuse, recycling or transfer for treatment. Completion requires an outcome for every received item and each device entry's total outcome weight must stay within its measured weight.
5. **Review the results.** Users can see the activity history and **My contribution**. Center staff see their center's totals. Administrators can review requests and outcomes under **Collection requests**. Community figures count confirmed handovers for received quantities and measured weights. Outcome totals come from completed requests, with transfers for treatment reported separately from confirmed recycling.

## Screenshots

A few highlights from the running application (using sample Sri Lankan data):

**Home page** — Introduces SecondCircuit, explains how handover works, and shows live community impact totals.

![Home page](screenshots/21-home-page.png)

**Recycling centers directory** — Lets visitors search approved centers by name, district, town, device category, or collection method.

![Recycling centers directory](screenshots/06-centers-directory.png)

**My contribution** — Summarizes devices handed over, confirmed recycled weight, and the outcome breakdown.

![My contribution](screenshots/19-user-contribution.png)

**Administrator dashboard** — Shows platform-wide user counts, center counts, request totals, and overall impact.

![Administrator dashboard](screenshots/24-admin-dashboard.png)

<details>
<summary>View all public pages (5 screenshots)</summary>

**Home page** — Introduces SecondCircuit, explains how handover works, and shows live community impact totals.

![Home page](screenshots/21-home-page.png)

**Recycling centers directory** — Lets visitors search approved centers by name, district, town, device category, or collection method.

![Recycling centers directory](screenshots/06-centers-directory.png)

**Center details** — Displays a center's address, opening hours, contact details, services, and accepted devices.

![Center details](screenshots/07-center-details.png)

**About page** — Explains why SecondCircuit exists and how it supports device reuse and recycling.

![About page](screenshots/22-about-page.png)

**Responsible recycling guide** — Gives simple advice on battery safety, clearing personal data, and finding authorized facilities.

![Responsible recycling guide](screenshots/23-recycling-guide-page.png)

</details>

<details>
<summary>View account and center application pages (4 screenshots)</summary>

**Create an account** — Regular users register with their name, email, phone number, district, town, and password.

![Create an account](screenshots/01-register-page.png)

**Sign in** — Users sign in with their email and password to open their dashboard.

![Sign in](screenshots/02-sign-in-page.png)

**Center application form** — Users apply to operate a recycling center by entering contact details, accepted devices, services, and collection methods.

![Center application form](screenshots/03-center-application-form.png)

**Pending application status** — Shows the submitted center application while it waits for administrator review.

![Pending application status](screenshots/04-center-application-pending.png)

</details>

<details>
<summary>View user workflow pages (7 screenshots)</summary>

**User dashboard** — Shows the user's request counts, active requests, and personal environmental contribution.

![User dashboard](screenshots/16-user-dashboard.png)

**New collection request** — Users choose pickup or drop-off, pick a preferred date, and add one or more devices.

![New collection request](screenshots/08-create-request-form.png)

**Review collection request** — Lets the user check all entered details before submitting the request.

![Review collection request](screenshots/09-create-request-review.png)

**My requests** — Lists the user's submitted requests with search, status, and date filters.

![My requests](screenshots/17-user-requests.png)

**Completed request details** — Shows the full request summary, measured weights, recorded outcomes, and activity history.

![Completed request details](screenshots/18-user-request-details-completed.png)

**My contribution** — Summarizes devices handed over, confirmed recycled weight, and the outcome breakdown.

![My contribution](screenshots/19-user-contribution.png)

**User profile** — Allows the signed-in user to view their email, update contact details, and change their password.

![User profile](screenshots/20-user-profile.png)

</details>

<details>
<summary>View center staff workflow pages (6 screenshots)</summary>

**Recycling center dashboard** — Shows incoming, scheduled, and completed request counts along with center impact totals.

![Recycling center dashboard](screenshots/14-staff-dashboard.png)

**Center requests** — Lists collection requests assigned to the center with filters for status and dates.

![Center requests](screenshots/10-staff-center-requests.png)

**Schedule collection** — After accepting a request, center staff confirm the handover date and add instructions.

![Schedule collection](screenshots/11-staff-request-schedule.png)

**Record device receipt** — Staff confirm the received quantities and measured weights at handover.

![Record device receipt](screenshots/12-staff-request-receive.png)

**Record processing outcomes** — Staff log whether each device was repaired, reused, recycled, or transferred for treatment before completing the request.

![Record processing outcomes](screenshots/13-staff-request-outcomes.png)

**Center profile** — Approved center staff can update their public contact person, email, phone, and opening hours.

![Center profile](screenshots/15-staff-center-profile.png)

</details>

<details>
<summary>View administrator workflow pages (4 screenshots)</summary>

**Administrator dashboard** — Shows platform-wide user counts, center counts, request totals, and overall impact.

![Administrator dashboard](screenshots/24-admin-dashboard.png)

**Review recycling centers** — Administrators inspect center applications and approve, reject, suspend, or reactivate centers.

![Review recycling centers](screenshots/05-admin-centers-review.png)

**All collection requests** — Lets administrators search and inspect collection requests across all centers.

![All collection requests](screenshots/25-admin-requests.png)

**User accounts** — Lets administrators search user accounts and activate or deactivate access.

![User accounts](screenshots/26-admin-users.png)

</details>

## Architecture and data

The [frontend](frontend/) is a React single-page app written in JavaScript and built with Vite. React Router handles page navigation and Axios sends API requests. The [Spring Boot backend](backend/) uses Spring MVC for REST endpoints, Spring Security for session authentication and permissions, and Spring Data MongoDB for persistence. Controllers validate requests, services enforce business rules, and repositories and `MongoTemplate` read and write data.

| MongoDB collection | Contents |
| --- | --- |
| `users` | Profiles, roles, activation state and BCrypt password hashes. Account email is unique. |
| `recycling_centers` | Center applications, verification decisions, status and public service information. Each center is linked to one operator account. |
| `collection_requests` | Requests linked to a requester and center, with embedded device entries, outcomes and activity history. The request reference is unique, and a submission key prevents duplicate retries for the same requester. |

### REST API reference

| Methods and paths | Purpose |
| --- | --- |
| `GET /api/health`, `GET /api/impact`, `GET /api/categories` | Public database health, community figures and supported device categories. |
| `GET /api/centers`, `GET /api/centers/{id}` | Public center directory and details. Directory filters are `search`, `district`, `town`, `category`, `method` and `page`. |
| `GET /api/auth/csrf`, `POST /api/auth/register`, `POST /login`, `POST /logout`, `GET /api/auth/me` | Fetch a CSRF token, register, open or close a session and view the current account. |
| `GET /api/users/profile`, `PUT /api/users/profile`, `PUT /api/users/password` | Read or update your profile and change your password. |
| `POST /api/centers/apply`, `GET /api/centers/my-center`, `PUT /api/centers/my-center` | Apply to operate a center, check your application and update contact details as center staff. |
| `POST /api/ai/device-helper` | Suggest device category, condition, estimated weight, safety warning and reuse/recycling tip from a short description. |
| `POST /api/requests`, `GET /api/requests`, `GET /api/requests/{id}` | Create, list and view requests within the caller's role and ownership permissions. List parameters include `page`, `assigned`, `status`, `search`, `from` and `to`. |
| `PATCH /api/requests/{id}/accept`, `/reject`, `/schedule`, `/receive`, `/processing`, `/complete` | Advance or reject a request as assigned center staff. Each suffix uses the same `/api/requests/{id}` prefix. |
| `PATCH /api/requests/{id}/cancel`, `PUT /api/requests/{id}/outcomes` | Cancel an eligible request or save outcomes while it is processing. Only assigned staff can save outcomes. |
| `GET /api/dashboard` | View dashboard statistics for your role. Use `personal=true` for your own request activity and contribution. |
| `GET /api/admin/users`, `PATCH /api/admin/users/{id}/status` | Search accounts and manage activation as an administrator. |
| `GET /api/admin/centers`, `PATCH /api/admin/centers/{id}/approve`, `/reject`, `/suspend`, `/reactivate` | Review center applications and manage center status as an administrator. The action suffixes use the `/api/admin/centers/{id}` prefix. |

API clients keep the HTTP-only session cookie and send the CSRF token from `GET /api/auth/csrf` in the returned `headerName` for write requests. Get a fresh token after signing in or signing out. `POST /login` expects form-encoded `email` and `password`. Sessions expire after 30 minutes of inactivity.

`POST /api/requests` requires a UUID in the `Idempotency-Key` header. Reuse that UUID when retrying the same submission, and generate a new one for a different request. Page numbers start at `0`. Request date filters use `YYYY-MM-DD` and include both endpoints in the Asia/Colombo time zone.

## Try the complete workflow

For local MongoDB, set this in the backend terminal before creating the demo administrator. Restart the backend if it is already running.

```powershell
$env:MONGODB_URI = 'mongodb://127.0.0.1:27017/secondcircuit_demo'
```

Create the administrator in this database using the setup above. The following entries are fictional.

| Record | Example |
| --- | --- |
| Requester | Vishnu in Jaffna, `vishnu@example.com` |
| Center operator | Thaksi in Vavuniya, `thaksi@example.com` |
| Center application | Vavuniya Green Technology Center, Station Road, Vavuniya. Open weekdays from 9 am to 5 pm. Accept laptops and tablets for recycling by drop-off. |
| Request and outcome | One Dell Latitude laptop for drop-off. Record a measured weight of `2.05 kg` at receipt, then record it as recycled at `2.05 kg`. |

1. Register Thaksi and submit the center application. Sign in as the administrator and approve it. Confirm it appears in the public directory.
2. Register Vishnu and submit the drop-off request. Sign in as Thaksi and accept it, schedule it for today or a future date, then use the receipt and processing screens to complete the request.
3. Sign in as Vishnu and verify the completed request under **My requests**. Check that **My contribution** shows one recycled device and `2.05 kg` of confirmed recycled weight.
4. Restart the backend using the same demo database. Sign in again and confirm the center, request history and outcomes are still there.

## Testing and packaging

From `backend`, run the JUnit and Spring Boot tests.

```powershell
.\mvnw.cmd test
```

To include the MongoDB workflow test, set `MONGODB_TEST_URI` to an isolated test database before running Maven. The test uses and removes its own fixtures.

```powershell
$env:MONGODB_TEST_URI = 'mongodb://127.0.0.1:27017/secondcircuit_test'
.\mvnw.cmd test
Remove-Item Env:MONGODB_TEST_URI
```

To build the application as one JAR, run these commands from the repository root. Build React first so Maven can include its output.

```powershell
cd frontend
npm.cmd ci
npm.cmd run build
cd ../backend
.\mvnw.cmd clean package
java -jar target/secondcircuit-0.1.0-SNAPSHOT.jar
```

Open [http://localhost:8080](http://localhost:8080). Spring Boot serves the built frontend and REST API from the same address.

## Current limitations

- Center approval reflects a review inside SecondCircuit. Use the links in the recycling guide for official information.
- Staff arrange pickup and drop-off dates and enter weights as part of the handover. Scheduling changes and outcomes appear in the request activity history.
- The center profile editor supports changes to contact details and opening hours. Changes to the address, accepted categories, services, collection methods or authorization details require administrator review.
- Authentication sessions are stored by the running backend, so users sign in again after a restart. MongoDB stores the application records.

Homepage photo by [Fotografia Lui Vlad on Pexels](https://www.pexels.com/photo/smartphone-repair-tools-on-a-workbench-31862953/).

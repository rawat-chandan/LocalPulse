# LocalPulse

Live updates for Mumbai local trains, reported by commuters and ranked by how reliable each reporter has been.

Commuters report delays, mega blocks and platform problems. Others at the same station confirm or deny them.
A trust score decides how much each voice counts, so a group of fake accounts cannot push a false report.

<p>
  <img src="docs/reports.png" width="270" alt="Updates at Dadar, with the station sign, next trains, likely delays and the line map.">
  <img src="docs/why.png" width="270" alt="A rush of 12 new accounts at Andheri is flagged, and the Why panel shows they add nothing.">
  <img src="docs/trains.png" width="270" alt="Trains from Dadar to Andheri, with the fast train that arrives first on top.">
</p>

## Features

**Reports you can trust**

- **Trust score.** Built only from past accuracy. New accounts carry almost no weight.
- **"Why?" on every report.** Shows who counted, who did not, and what is still missing to settle it.
- **Protection against coordinated fakes.** Phone sign-up, a location check, a timetable check and burst detection.
- **Voice reports.** Say it in Hindi, Marathi or English, check the filled form, send it.
- **Offline mode.** Shows the last updates without a network, and sends reports later with the time they were made.

**Before you board**

- **Coach-wise crowd meter**, and which coach to board for your exit.
- **Delay forecast** from a small machine learning model, with the reasons.
- **Fast or slow:** which train gets there first, delays included.
- **AC trains** to your station, with their live status, or "unknown" when nobody has said anything.
- **Ticket queue meter**, and where the ladies and disabled coaches stop.

**Warnings**

- **Platform changes** for everyone at that station.
- **Monsoon mode:** where the water is, and where trains may stop.
- **Last train** reminder, 20 minutes before.
- **SOS.** Alerts signed-in users near the same station and shows the 139 and 112 helplines. It does not contact the police.

**Community**

- **Lost and found** by line, with possible matches and private messages.
- **Badges and a leaderboard** for people who are right often. Joining is optional.
- **Profile** with your activity, reports, usual stations, and how your trust score changed.

## Run it

You need Docker.

```
docker compose up --build
```

Open http://localhost:8080. The API docs are at http://localhost:8080/swagger-ui.html.

The first build takes a few minutes. This starts demo mode: it loads made-up reports and shows the sign-in code on screen instead of sending an SMS.
Sign in as `9000000001` to get a moderator account. In demo mode you can also act as if you are at any station.

## How a report gets confirmed

1. A user reports something at a station. If the same claim is already live, they are added to it instead.
2. The location check decides if they count: within 800 m, with a usable GPS reading, and not a jump across the city.
3. Their trust weight is added to one side. All new accounts together are capped at 0.3.
4. A report is confirmed or rejected when one side leads by 1.0, with at least two trusted commuters or a moderator.
5. Everyone who took part gains or loses trust.

The cap is lower than the lead that is needed, so no number of new accounts can ever settle a report.

## Read more

| Document | What is in it |
| --- | --- |
| [Architecture](docs/architecture.md) | How the parts fit together, with a diagram for every flow |
| [API](docs/api.md) | Every call, what it needs and what it does |
| [Databases](docs/databases.md) | What is stored where, and why |
| [Design notes](docs/design.md) | Formulas, attacks considered, known limits |
| [Hosting](docs/hosting.md) | How to put a safe public demo online |

## Stack

| Part | Choice | Why |
| --- | --- | --- |
| API | Java 21, Spring Boot 4 | Transactions matter here: a report and its trust changes settle together |
| Data | PostgreSQL 18, Flyway | Advisory locks keep parallel votes correct |
| Fast state | Redis 8 | Sign-in codes, rate limits, forecast cache, and live events across app instances |
| Delay model | Python 3.13, FastAPI, XGBoost | The ML tools are in Python, and the app works without it |
| Web | React 19, TypeScript, Vite | Small mobile-first client |
| Tests | JUnit 5, Testcontainers | Run against real PostgreSQL and Redis |

## Folders

```
server/   Java API, one package per feature: report, trust, crowd, delay, sos, lost ...
web/      React app, folders with matching names
ml/       Delay model and its training
docs/     Architecture, API, databases, design, hosting
```

## Develop

```
docker compose up -d db redis
cd server && mvn spring-boot:run -Dspring-boot.run.profiles=demo
cd web && npm install && npm run dev
```

To see forecasts while developing, start the model too, and set `DELAY_MODEL_URL=http://localhost:8000` for the server:

```
cd ml && pip install -r requirements-dev.txt && uvicorn localpulse_ml.service:app
```

Run the tests with `cd server && mvn verify`, which needs Docker, and `cd ml && pytest`.

Outside demo mode, set `JWT_SECRET`, `PHONE_PEPPER`, `DATABASE_URL`, `DATABASE_USER`, `DATABASE_PASSWORD` and
`REDIS_HOST`, and add an `OtpSender` bean for your SMS provider. The app does not start without them.

## Sample data

Do not plan a real trip with it yet. The timetable is **generated**, not the official one, and so are the fast and AC trains.
Exits and coach positions are samples too. The delay model has only learned from **made-up data**: that shows the
pipeline works, and says nothing about real trains.

Station coordinates come from [DataMeet](https://github.com/datameet/railways) and Wikipedia. The two agree within 300 m,
except for Seawoods-Darave and the branches to Kasara, Khopoli and Dahanu Road, which were not checked twice.
Rain comes from [Open-Meteo](https://open-meteo.com/). LocalPulse is not connected to Indian Railways.

## Helplines

139 is the railway helpline, press 1 for security. It replaced the RPF number 182 in
[April 2021](https://www.pib.gov.in/Pressreleaseshare.aspx?PRID=1703201) and is
[linked to 112](https://www.pib.gov.in/PressReleseDetailm.aspx?PRID=2078095), the national emergency number.

## License

[MIT](LICENSE)

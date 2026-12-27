# LocalPulse

Live updates for Mumbai local trains, reported by commuters and ranked by how reliable each reporter has been.

Commuters report delays, mega blocks and platform problems. Others at the same station confirm or deny them.
A trust score decides how much each voice counts, so a group of fake accounts cannot push a false report.

<p>
  <img src="docs/reports.png" width="270" alt="Updates at Dadar, with the station sign, next trains and the line map.">
  <img src="docs/why.png" width="270" alt="A rush of 12 new accounts at Andheri is flagged, and the Why panel shows they add nothing.">
  <img src="docs/crowd.png" width="270" alt="Crowd meter for a 12-coach train, with the emptiest coach named.">
</p>

## Features

- **Trust score.** Built only from past accuracy. New accounts carry almost no weight.
- **"Why?" on every report.** Shows who counted, who did not, and what is still missing to settle it.
- **Protection against coordinated fakes.** Phone sign-up, a location check, a timetable check and burst detection.
- **Coach-wise crowd meter.** Shows how full each coach is and which one is emptiest.
- **Line map.** Every station on the line, with confirmed and unconfirmed problems marked.
- **SOS.** Alerts signed-in users near the same station and shows the 139 and 112 helplines. It does not contact the police.
- **Lost and found.** Posts by line, possible matches marked, and private messages without sharing a number.
- **Live updates.** Changes reach open pages through server-sent events.

## Run it

You need Docker.

```
docker compose up --build
```

Open http://localhost:8080. The API docs are at http://localhost:8080/swagger-ui.html.

This starts demo mode: it loads made-up reports and shows the sign-in code on screen instead of sending an SMS.
Sign in as `9000000001` to get a moderator account. In demo mode you can also act as if you are at any station.

## How a report gets confirmed

1. A user reports something at a station. If the same claim is already live, they are added to it instead.
2. The location check decides if they count: within 800 m, with a usable GPS reading, and not a jump across the city.
3. Their trust weight is added to one side. All new accounts together are capped at 0.3.
4. A report is confirmed or rejected when one side leads by 1.0, with at least two trusted commuters or a moderator.
5. Everyone who took part gains or loses trust.

The cap is lower than the lead that is needed, so no number of new accounts can ever settle a report.
[docs/design.md](docs/design.md) has the formulas, the attacks considered and the known limits.

## Stack

| Part | Choice | Why |
| --- | --- | --- |
| API | Java 21, Spring Boot 4 | Transactions matter here: a report and its trust changes settle together |
| Data | PostgreSQL 18, Flyway | Advisory locks keep parallel votes correct |
| Fast state | Redis 8 | Sign-in codes, rate limits, and live events across app instances |
| Web | React 19, TypeScript, Vite | Small mobile-first client |
| Tests | JUnit 5, Testcontainers | Run against real PostgreSQL and Redis |

It is one deployable app, split into modules: `auth`, `network`, `trust`, `integrity`, `report`, `crowd`, `live`, `sos`, `lost`.

## Develop

```
docker compose up -d db redis
cd server && mvn spring-boot:run -Dspring-boot.run.profiles=demo
cd web && npm install && npm run dev
```

Run the tests with `cd server && mvn verify`. They need Docker.

Outside demo mode, set `JWT_SECRET`, `PHONE_PEPPER`, `DATABASE_URL`, `DATABASE_USER`, `DATABASE_PASSWORD` and
`REDIS_HOST`, and add an `OtpSender` bean for your SMS provider. The app does not start without them.

## Sample data

The timetable is **generated**, not the official one, and coach positions are approximate.
Station coordinates were checked against [DataMeet](https://github.com/datameet/railways) and Wikipedia: all are within
300 m, except Seawoods-Darave, which has no second source yet.
LocalPulse is not connected to Indian Railways.

## Helplines

139 is the railway helpline, press 1 for security. It replaced the RPF number 182 in
[April 2021](https://www.pib.gov.in/Pressreleaseshare.aspx?PRID=1703201) and is
[linked to 112](https://www.pib.gov.in/PressReleseDetailm.aspx?PRID=2078095), the national emergency number.

## License

[MIT](LICENSE)

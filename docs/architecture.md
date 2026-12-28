# Architecture

How LocalPulse is built, and what happens on every tap. See also [the API list](api.md),
[what is stored where](databases.md) and [the design notes](design.md) with the formulas.

## The whole system

```mermaid
flowchart LR
    phone["Phone browser<br/>React app + service worker"]
    app["App server<br/>Java 21, Spring Boot"]
    pg[("PostgreSQL<br/>everything that must last")]
    redis[("Redis<br/>everything short-lived")]
    ml["Delay model<br/>Python, FastAPI, XGBoost"]
    rain["Open-Meteo<br/>rain in Mumbai"]

    phone -- "HTTPS, JSON" --> app
    app -. "live events (SSE)" .-> phone
    app -- SQL --> pg
    app -- "codes, limits, cache, events" --> redis
    app -- "POST /predict" --> ml
    ml -- "every 15 minutes" --> rain
    ml -- "reads history at 3 am" --> pg
```

| Part | Its job | Why it is separate |
| --- | --- | --- |
| Phone app | Shows everything, finds the location, keeps the last answers for offline use | It has to work on a bad network |
| App server | All rules: sign-in, trust, settling reports | One place decides, so a changed phone app cannot cheat |
| PostgreSQL | Users, reports, trust, timetable | A report and its trust changes must be saved together or not at all |
| Redis | Sign-in codes, rate limits, forecast cache, live events | This data expires by itself, and is read very often |
| Delay model | Guesses how late a train will be | The ML libraries are in Python, and the app keeps working when it is down |

The app server is one program, not many microservices. It is split into packages by feature, and the web folders have
matching names (`profile` puts together what `trust`, `community` and `report` work out), so the code of a feature is easy to find on both sides.

| Package | Does |
| --- | --- |
| `auth` | Phone sign-in, guests, tokens, who may call what |
| `network` | Lines, stations, timetable |
| `report`, `integrity` | Reports, answers, and the checks against fakes |
| `trust` | The trust score, and the average used by both meters |
| `crowd`, `boarding`, `queue` | Coach crowd, which coach to board, ticket queue |
| `delay`, `journey`, `ac` | Forecasts, fast or slow, AC trains |
| `platform`, `water` | Platform change alerts, monsoon mode |
| `sos`, `lost`, `community`, `voice` | SOS, lost and found, badges, spoken reports |
| `live` | Tells open apps that something changed |

## How every request travels

```mermaid
flowchart LR
    tap[Tap] --> token{"Needs sign-in?"}
    token -- "yes, no valid token" --> no[401]
    token -- ok --> valid{"Input valid?"}
    valid -- no --> bad[400]
    valid -- yes --> limit{"Too many requests?<br/>Redis"}
    limit -- yes --> many[429]
    limit -- no --> rules["Feature rules"]
    rules --> db[(PostgreSQL)]
    db --> answer[JSON answer]
    db -. "after the save" .-> live["Live event to everyone<br/>on that line"]
```

Reading needs no account. Writing always does. The exceptions are SOS alerts, private chats and your own profile, which
need an account to read too. The rate limit is checked only where something is written.

## Sign up and sign in

There is one step for both: the first sign-in with a number creates the account.

```mermaid
sequenceDiagram
    participant P as Phone
    participant A as App server
    participant R as Redis
    participant D as PostgreSQL
    P->>A: POST /api/auth/otp (phone)
    A->>R: Count requests for this phone and this IP
    A->>R: Save the hash of a 6-digit code, 5 minutes
    A-->>P: "sent" (demo mode also returns the code)
    P->>A: POST /api/auth/verify (phone, code)
    A->>R: Read the hash and count the try, at most 5
    A->>R: Right code: delete it, so it works only once
    A->>D: Create the user if new (hash of the phone, never the number)
    A-->>P: Token (JWT), valid 30 days
    Note over P: Every later call sends "Authorization: Bearer token"
```

- **Why Redis for the code?** It deletes the code after five minutes by itself, and counting tries is one fast step.
- **Why a JWT?** The server can check it without looking anything up, so it stores no sessions.
- **No SMS is sent yet.** That needs a paid provider. The code is ready for one: add an `OtpSender`.
- **On the public demo** nobody can use a number. `POST /api/auth/guest` makes a new account with almost no trust.

## A user reports something

This is the heart of the app.

```mermaid
sequenceDiagram
    participant P as Phone
    participant A as App server
    participant D as PostgreSQL
    participant R as Redis
    participant O as Other phones
    P->>A: POST /api/reports (what, where, location)
    A->>R: Under 30 writes in 10 minutes?
    A->>D: Is the station on this line? What does the timetable say?
    A->>D: Lock this station and report type
    A->>D: Same claim already live? Join it, else create a report
    A->>A: Is the person really at the station?
    A->>D: Save their answer as evidence, with their trust weight now
    A->>D: Sudden rush of new accounts? Flag it
    A->>D: Enough weight on one side? Settle, and change trust
    A->>D: Commit, all of it together
    A->>R: Publish "western:report"
    R-->>A: Every app server hears it
    A-->>O: Live event "report"
    O->>A: GET /api/reports?line=western
    A-->>P: The report, and whether the answer counted
```

**Why the lock?** If two people report the same thing at the same moment, both would see "no report yet" and create two.
The lock makes them take turns. It covers one station and one type, so nobody else waits.

**Why does the event carry no data?** It only says "reports changed on Western". Each phone then asks for what it needs.
This way nobody receives something they should not see.

## Others say yes or no

`POST /api/reports/{id}/votes` with `CONFIRM` or `DENY` takes the same path as above, from the lock on. A person has one
answer per report and can change it. Reporting counts as the first "yes".

```mermaid
flowchart TD
    vote["Yes or no from a person"] --> near{"Near the station,<br/>good GPS, no impossible jump?"}
    near -- no --> shown["Saved, but adds nothing"]
    near -- yes --> new{"Trusted account?"}
    new -- "no" --> burst{"Part of a rush<br/>of new accounts?"}
    burst -- yes --> zero["Adds 0"]
    burst -- no --> cap["All new accounts together<br/>add at most 0.3"]
    new -- yes --> full["Adds its trust weight<br/>0.1 to 1"]
    zero --> sum
    cap --> sum
    full --> sum["Add up both sides"]
    sum --> lead{"One side leads by 1.0, has double the other,<br/>and has 2 trusted people or a moderator?"}
    lead -- "no, both reach 0.4" --> disputed[Disputed]
    lead -- no --> open[Unconfirmed]
    lead -- "yes wins" --> verified[Confirmed]
    lead -- "no wins" --> rejected[Rejected]
```

Because 0.3 is less than 1.0, no number of new accounts can confirm anything. If the timetable contradicts the report,
the "yes" side counts half. A crowd reading from inside a train counts as "no" to a report that it never came.

`GET /api/reports/{id}/why` shows this sum for one report. It gives counts, never names.

### The life of a report

```mermaid
stateDiagram-v2
    [*] --> Unconfirmed
    Unconfirmed --> Disputed: both sides strong
    Disputed --> Unconfirmed
    Unconfirmed --> Confirmed: "yes" wins
    Unconfirmed --> Rejected: "no" wins
    Disputed --> Confirmed
    Disputed --> Rejected
    Confirmed --> Over: people say it has ended
    Over --> [*]
    Rejected --> [*]
```

A report also leaves the feed when its time runs out, from 30 minutes for a platform change to 6 hours for a mega block.
It stays in the database.

## How trust changes

```mermaid
flowchart LR
    settled["Report settles"] --> who{"Did this person<br/>get it right?"}
    who -- "right, at the station" --> plus["+1, at most 3 a day"]
    who -- "right, from elsewhere" --> none["No change"]
    who -- wrong --> minus["-2, or -3 in a rush"]
    plus --> event[("trust_event<br/>history, never edited")]
    minus --> event
    event --> profile[("trust_profile<br/>current totals")]
    profile --> weight["Weight for the next answer"]
```

It happens in the same transaction that settles the report, so the two can never disagree. Old history fades: it is worth
half after 90 days. Badges and the leaderboard are calculated from `trust_event` whenever somebody opens them.

## Live updates

```mermaid
flowchart LR
    write["Someone writes"] --> commit["PostgreSQL commit"]
    commit --> publish["Redis channel<br/>localpulse:live"]
    publish --> s1["App server 1"]
    publish --> s2["App server 2"]
    s1 -. SSE .-> a["Phones on this line"]
    s2 -. SSE .-> b["Phones on this line"]
    a --> refetch["Ask again for<br/>what is on screen"]
    b --> refetch
```

- **Why SSE and not WebSocket?** News only goes from server to phone. SSE is plain HTTP and reconnects by itself.
- **Why through Redis?** With two app servers, a report saved on one must also reach phones connected to the other.
- **Why after the commit?** Otherwise a phone could ask before the new data is there.
- If the stream is cut, phones still ask again every minute.

## Trains: crowd, coach, delay

### Crowd meter

`POST /api/crowd` checks that the train is at that station about now and that the person is near it. It saves the reading
with the trust weight, and tells the report module that the train was seen. `GET /api/trains/{id}/crowd` averages the
last 45 minutes per coach: trusted and newer readings weigh more. The ticket queue works the same way.

### Which coach to board

`GET /api/trains/{id}/coach` adds the walk to your exit and how full the coach is, and picks the lowest total. It only
believes levels that a trusted person reported.

### Delay forecast

```mermaid
sequenceDiagram
    participant P as Phone
    participant A as App server
    participant R as Redis
    participant D as PostgreSQL
    participant M as Delay model
    P->>A: GET /api/stations/dadar/delays?line=western
    A->>R: Forecast saved in the last 2 minutes?
    alt yes
        R-->>A: Use it
    else no
        A->>D: Next trains, delay reports of the last 15 minutes, water on the line
        A->>M: POST /predict, waits at most 0.8 seconds
        M->>M: Add the rain, ask the model
        M-->>A: Likely delay, the 80% limit, and the reasons
        A->>R: Save for 2 minutes
    end
    A-->>P: Forecast, or "not available"
```

At 3 am the model service reads the last 90 days from the view `delay_observation`. It trains a new model only when there is
enough real data, and uses it only when it beats "assume the usual delay". Until then it runs on made-up data, and the
app says so.

### Fast or slow, and AC trains

`GET /api/journeys` takes the next trains between two stations and adds the delay of each: what commuters said today, else
the forecast, else nothing. The earliest arrival is on top. `GET /api/stations/{id}/ac-trains` uses only what commuters said,
and answers "unknown" when nobody said anything.

## Warnings: platform change and water

Both start as normal reports with the normal checks. They are shown more loudly, so they have one more rule: at least one
trusted person near the station must back them, and they must not be part of a rush. The database view `warning_report`
holds that rule once for both. The app then asks `GET /api/stations/{id}/platform-changes` and `GET /api/lines/{id}/water`.

## SOS

```mermaid
sequenceDiagram
    participant P as Person in danger
    participant A as App server
    participant D as PostgreSQL
    participant N as People nearby
    Note over P: 139 and 112 can be called from the same screen, even signed out
    P->>A: Hold 1.5 s: POST /api/sos (location, train, coach)
    A->>A: Find the nearest station
    A->>D: Save the alert, one open alert per person
    A-->>N: Live event "sos" on every line
    N->>A: GET /api/sos?station=
    A-->>N: Alerts within 5 km, without name or exact place
    N->>A: POST /api/sos/{id}/responses (I am coming, or I called)
    A-->>P: Live event, then "2 people are coming"
    P->>A: POST /api/sos/{id}/end (I am safe)
```

Trust is not checked here, because someone in danger may have signed up a minute ago. An alert ends after 20 minutes. It reaches
only people who have the app open, and it does **not** contact the police.

## Lost and found

`POST /api/lost` saves a post. `GET /api/lost?line=` returns the open ones, and tells owners how many opposite posts could
match: same line, same category, at most 3 days apart. `POST /api/lost/{id}/messages` starts a private conversation inside the
app. The owner sees all conversations about the item, everybody else only their own.

## Speaking a report

The browser turns speech into text. `POST /api/reports/draft` finds the type, minutes, platform and station in the sentence
and returns a filled form. Nothing is saved. The person checks it and presses Send, which is a normal `POST /api/reports`.

## Without a network

```mermaid
flowchart TD
    open["App is opened"] --> sw["Service worker asks the network first"]
    sw -- works --> fresh["Show it, and save a copy on the phone"]
    sw -- fails --> old["Show the saved copy with its time"]
    report["Report without network"] --> wait["Waits on the phone<br/>with its time and location"]
    wait -- "network is back" --> send["POST /api/reports with madeAt"]
    send --> check{"Still matters?"}
    check -- yes --> normal["Normal checks, for the time it was made"]
    check -- no --> drop["Refused, and the person is told"]
```

SOS alerts, private chats and your profile are never kept for offline use.

## Running it

| Mode | Command | Sign-in | Data |
| --- | --- | --- | --- |
| Demo, on your computer | `docker compose up --build` | Any number, code on screen | Sample reports |
| Showcase, public | `docker compose -f compose.showcase.yml up -d --build` | Guests only | Sample reports, reset every 2 hours |
| Showcase on Render | `render.yaml`, see [hosting.md](hosting.md) | Guests only | Sample reports, also reset at every start |
| Real | Your own settings and an SMS provider | Phone and SMS | Real |

In the image, the web files are inside the Java app, so one address serves the pages and the API. [hosting.md](hosting.md)
also shows how to put the pages on another site.

Every pull request is built and tested by GitHub Actions: server tests with a real PostgreSQL and Redis, the web build,
the model tests, and a start of the complete system.

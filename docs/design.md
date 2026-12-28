# Design

## Trust score

The `trust` module owns its own tables. Other modules can read a weight and hand back outcomes, nothing more.

```
accuracy   = (correct + 1) / (correct + wrong + 2)
confidence = n / (n + 8)              n = correct + wrong
weight     = 0.02 + 0.98 * confidence * max(0, 2 * accuracy - 1)
```

| History | Weight |
| --- | --- |
| New account | 0.02 |
| 3 right | 0.18 |
| 10 right | 0.47 |
| 30 right | 0.75 |
| 10 right, 10 wrong | 0.02 |
| Mostly wrong | 0 |

- A wrong report counts as 2, or 3 if it was part of a burst.
- History loses half its value every 90 days.
- At most 3 right reports are credited in 24 hours.
- Agreeing with a report that is already settled earns nothing.
- `trust_event` is append-only, so every score can be explained.

**Cold start.** If only trusted users can confirm a report, someone has to be trusted first. Moderators have a
weight of 1 and are set in the server config. Trust spreads from them to the users they agree with.

## Settling a report

Each side adds up the weights of the users who count. Accounts under 0.1 are "new" and share a cap of 0.3.

- **Confirmed or rejected:** one side leads by 1.0 and has at least double the other, with two trusted users or a moderator.
- **Disputed:** both sides reach 0.4.
- **Over:** after confirmation, "not true" means it has ended, and the same rule closes the report.

Order in the feed is `credibility * severity * freshness`, times 0.2 when the report is flagged as a burst.

`GET /api/reports/{id}/why` returns this sum for one report: trusted and new accounts on each side, their weight,
the answers that failed the location check, and what is missing. It gives counts only, never who said what.

## Attacks and answers

| Attack | Answer |
| --- | --- |
| Many new accounts report the same fake | The 0.3 cap. Startup fails if the cap is ever set above the settling lead |
| They all do it at once | Burst flag: 8 or more accounts in 5 minutes, at least 70% new. Their weight drops to 0 |
| They spread it over trains and platforms | Bursts are counted per station and report type |
| Reporting from home | Location check. Such reports earn nothing if right and still cost trust if wrong |
| Faked GPS that jumps around | More than 120 km/h between two stations does not count |
| "The train never came", but it did | Compared with the timetable. Crowd readings from on board count against it |
| Building trust fast, then lying | Daily credit limit, and wrong reports cost double |
| Guessing sign-in codes | 5 tries per code, 3 codes per phone in 10 minutes, 20 per IP in an hour |

A real incident also causes a rush of reports. That is why a burst needs mostly new accounts, and why trusted
users keep their full weight during one.

## Concurrency

Every write about one station and report type takes a PostgreSQL advisory lock for the length of the transaction.
This stops two people from creating the same report twice, and stops a report from settling twice when votes arrive
together. Settling then takes one more lock for trust. The order is always topic first, trust second, so the two
cannot deadlock. The cost is that votes on one topic wait in line, which is fine at this size.

## Your own report

The author can edit a report for 15 minutes while nobody else has answered, and delete it until others confirm it. After
that it belongs to everyone who answered, so changing it would change what they said yes to. Authors cannot vote on their
own report.

## Crowd meter

A person can only report the coach they are in and the ones next to it, because nobody can see further. The coach they
name first stays theirs on that train for 10 minutes.

The level of a coach is the average of recent readings, weighted by trust and by age (`exp(-minutes / 15)`).
Only the latest reading per user counts. New accounts share a cap of 0.1 per coach, and a coach is only recommended
once a trusted user has reported it.

## SOS

`POST /api/sos` picks the station nearest to the sender and shows the alert to signed-in users whose chosen station is
within 5 km, on any line. It ends when the sender says so, or after 20 minutes.

- **Trust is not checked.** Someone in danger may have signed up a minute ago. Abuse is held back by a location check,
  one open alert per person, 3 alerts a day, and moderators who can end one.
- **"I am coming" needs a location within 5 km**, so nobody far away can give false hope.
- **The button must be held** for 1.5 seconds, so a pocket cannot send it.
- **Only signed-in users see alerts**, with the nearest station, coach and train. Never the sender or exact location.

Limits: it reaches only people who have the app open, since there are no push notifications yet. A signed-in user can
choose any station, so an alert is not hidden from someone who goes looking for it.

## Lost and found

Posts belong to a line and stay up for 14 days or until the owner closes them. `GET /api/lost?line=` also tells owners how
many opposite posts could match: same line and category, at most 3 days apart.

- **Messages go through the app.** Phone numbers are only stored as a hash, so there is no number to share.
- **Each person who writes gets a separate conversation.** The owner sees all of them, everyone else only their own.
- **People are never named**, only "Person 1", and no user id leaves the server.
- **Fake claims:** finders are told to leave one detail out and ask for it.

Limits: there are no photos, and no notification while the app is closed.

## Coach suggestion

`GET /api/trains/{id}/coach?from=&to=&exit=&kind=` picks the coach with the lowest cost:

```
cost = walk / 11 + (level - 1) / 3      plus 1 when the coach is nearly impossible to board
```

- Both parts run from 0 to 1, so a full walk along the train weighs as much as a jump from empty to jammed.
- Only levels backed by a trusted commuter count. Otherwise the coach is treated as middling, so a few new accounts
  cannot steer people into a coach.
- It is a formula, not a model: there are only two inputs, and every answer can be explained in one sentence.
- Exits are **sample data**. Coaches are counted from the city end, because rakes shuttle without turning round.

## Platform change alert

A platform change matters for a few minutes and only to people at that station, so it does not wait in the feed. Everyone
who has that station open sees a banner, with a vibration, and a notification if they allowed it.

`GET /api/stations/{id}/platform-changes?line=` returns one change per train. Sending a crowd to the wrong platform is an
easy prank, so new accounts alone never raise the alert. One trusted person near the station raises it as "not confirmed
yet", and it turns to "confirmed" under the same rules as any other report. A confirmed platform wins over a newer
claim. It ends after 30 minutes or when commuters say it is over.

Water warnings follow the same rule, so both read the view `warning_report`, and the rule is written once.

## Ticket queue

People in the line say how long the wait is: under 5 minutes, 5 to 10, 10 to 20, or more. `GET` and
`POST /api/stations/{id}/queue` read and add it. It is averaged by the same code as the crowd meter (`LevelMeter`), so
the same rules hold: trusted people weigh more, new accounts share a small cap, one voice per person, and a reading
fades within 45 minutes. A reading needs a location near the station.

It belongs to the station, not to a line, because all lines share the ticket windows. When a trusted person reports a
long wait, the app suggests RailOne, the railway app that replaced UTS on 1 March 2026.

## Last train

`GET /api/stations/{id}/last-trains?line=` gives the last train to each end of the line, because the last one to Kasara
is not the last one to Kalyan. The service day ends at 3 am, so a train at 00:30 still belongs to the evening before. A person can ask for a warning 20
minutes before one of them. The choice stays on the phone, because the server has no need to know when somebody goes
home. The app checks the clock every 20 seconds and shows a banner, and a notification if the person allowed it.

**Limits:** the warning works only while the app is open, and the timetable is sample data, so the app says not to rely
on it for a real journey.

## Branches

Each line is one stretch from the city that then splits: Central at Kalyan (Kasara, Khopoli), Harbour at Wadala Road
(Panvel, Goregaon). `line_station.branch` holds the branch, and is empty on the shared stretch. Two stations are on one
route when either has no branch or both have the same. Water at Titwala therefore warns the Kasara branch, not Khopoli.

The kilometres are rounded, the branch trains are sample data, and the Hindi names were not checked against the boards.

## Ladies and disabled coaches

`GET /api/stations/{id}/reserved-coaches?line=` says where these coaches stop on the platform and which exit is closest,
so nobody has to run along a train that is about to leave. Above them, the app names the least crowded general coach of
the next train each way, from the crowd meter, and the exit to stand near. The ladies and disabled part
needs no train, because a rake keeps its order all day.
Trains do not turn round, so coach 1 is always at the city end.

A ladies coach is a whole coach and lives in `coach_layout`. A disabled compartment is part of a coach, so it has its own
table, `reserved_compartment`. **Both are sample data.** The only source found is the signs painted on each platform, and
the app tells people to follow those.

## Fast or slow

`GET /api/journeys?line=&from=&to=` lists the trains still to leave, the one that arrives first on top. A fast train that
runs late can lose to a slow one that does not, so the delay decides, not the name. The delay comes from the best source
there is, and the app says which:

1. **Commuters today.** A confirmed report about that train, or a trusted person on board. Someone who says how full
   coach 4 is must be in it, so the train was at that station at that minute.
2. **The delay model**, when nobody has said anything.
3. **The timetable alone**, when the model is off.

A late train is taken to stay as late as it is, which is simple and usually close. Cancelled trains are left out once
the report is confirmed. The fast trains are sample data like the slow ones: they leave every 20 minutes, skip the small
stations and run at 45 km/h.

## AC trains

AC trains are few, so waiting for one only pays if it is coming. `GET /api/stations/{id}/ac-trains?line=` lists only
those, each with what commuters said in the last hour: on time, late by how much, cancelled, or **unknown**. A train that
nobody mentioned is shown as unknown, never as on time. The status comes from the same place as in "Fast or slow", but
without the forecast, because a guess would look like news here. With `to`,
only trains that go there are listed. A train whose time has passed is dropped, unless people say that it is late.

Which trains are AC is sample data. Newspapers list some new timings, but no complete public list was found.

## Delay forecast

`ml/` is a small Python service with one job: given the next trains at a station, how late will each be? The app calls
it from `GET /api/stations/{id}/delays?line=` and keeps the answer in Redis for 2 minutes.

**The numbers are not real yet.** The first model learns from made-up data with rules we wrote ourselves: rush hours,
rain, quieter Sundays, incidents. On made-up days it had not seen, it is off by 2.1 minutes on average, and assuming the
usual delay is off by 2.45. That shows the pipeline works. It says nothing about real trains, and the app says so.

**The first model is a file in the repository** (`ml/localpulse_ml/first_model`). Small free servers can take very long to
train, and the made-up data never changes by itself, so building and starting only load the file. A test trains the model
again and fails if the file is out of date. Then run `python -m localpulse_ml.training` in `ml/` and commit the result.

| Choice | Why |
| --- | --- |
| Separate Python service | The ML libraries are in Python, and a crash or slow start there cannot take the app down |
| XGBoost | Small table of mixed inputs, missing values allowed, trains in seconds on a CPU |
| Two estimates, middle and 80% | One number hides the risk. "Likely 3, 8 of 10 under 6" is something to plan with |
| Baseline: median for the line, hour and kind of day | A model that cannot beat this is not worth running |
| Split by date, not at random | Trains of one day share their rain and incidents, so a random split would leak answers |
| SHAP values | They give the minutes each input adds, which fills the "Why?" panel |
| Saved as JSON | Loading a pickle can run code |

**Real data.** The view `delay_observation` collects what trains really did: the first trusted crowd reading on a train
at a station shows when it was there, on time or not. Training on delay reports alone would teach the model that every
train is late. Reports count only up to the moment the train was due, so no later answer leaks in.

**Every night at 3** it retrains on the last 90 days, once there are 2,000 observations over 30 days. Real and made-up
data are never mixed, and a new model is used only if it beats the baseline on the last fifth of the days.

**When something is down.** Without the model, the app waits at most 0.8 seconds, shows no forecast, and tries again
after 30 seconds. Without the weather service, rain counts as unknown, which the model has seen in training.

Rain comes from [Open-Meteo](https://open-meteo.com/) (CC BY 4.0). It needs no key, and is free for non-commercial use only.

## Monsoon mode

A water report says how bad it is: beside the tracks, on the tracks, or trains cannot pass. It is settled by the same
trust rules as any other report, so a group of new accounts cannot flood a line on the map.

`GET /api/lines/{id}/water` answers two questions.

- **Where is the water?** The worst report per station. Confirmed water is listed, and so is unconfirmed water once one
  trusted commuter near the station backs it. Anything that arrived in a burst is left out until it is confirmed.
- **Where may trains stop?** Two stations on each side of confirmed water on the tracks, because trains queue behind it.
  Two is a rule of thumb, not a measured number. Water beside the tracks warns nobody.

Stations are matched, not lines: water at Kurla shows on both Central and Harbour. Rising water is a new report, because
merging it into the old one would keep showing the lower level. A report lasts three hours unless commuters end it.

The delay model gets two inputs from the SQL function `water_before`: the worst confirmed level on the line, and how far
away it is. The live forecast and the training view call the same function, so the model never trains on something it
could not have known at that moment. In the made-up training data, water adds more delay the closer it is. That is an
assumption, and real reports replace it.

## Voice report

Typing on a crowded platform is slow, so a report can be spoken in Hindi, Marathi or English.

1. The browser turns speech into text. It is free and needs no account. Some browsers send
   the sound to a web service to do it, and the app says so. The sound never reaches LocalPulse. A browser without speech
   recognition shows a text box instead.
2. `POST /api/reports/draft` reads the sentence and returns a draft: what happened, minutes, platform, water level,
   station. It stores nothing.
3. The person sees the filled form and presses Send. Only then is it a report, with the same checks as any other.

The sentence is read with word lists, not a language model. There are only a few things to report, the rules cost nothing
to run, and each one has a test sentence. Three cases need care:

- "The train is **not** late" is not a report of a delay.
- "The **Kalyan** train is late" does not mean that the person is at Kalyan. A station counts only with a word such as
  "at", में or the Marathi ending ला.
- What is not understood stays empty for the person to fill in. The app never guesses a number.

## Offline mode

Networks drop between stations and in crowds, which is when people need the app.

**Reading.** A service worker (`web/public/sw.js`) keeps the app and the last answers on the phone. The network always
comes first, and saved answers are used only when it fails. A bar then says "No network. Showing updates from 7:02 pm",
so old news never looks live. Answers about the signed-in person, SOS alerts and private chats are never stored, and
signing out deletes the rest.

**Reporting.** A report made without network waits on the phone with its time and location, and is sent when the network
is back. The server handles it with care:

- `madeAt` sets when the report starts and ends, and what the timetable is compared with. A delay from 40 minutes ago
  lasts 5 more minutes, not 45. One that has already run out is refused.
- The travel check uses the time the person was there (`evidence.seen_at`), so somebody who sends from three stations
  later is not taken for a GPS cheat.
- The burst check uses the time of arrival, so many "late" reports at once still count as a burst.
- If commuters closed the same report in the meantime, the late one does not reopen it.
- Sending twice is harmless, because a person counts once per report.

**Limits:** reports are sent when the app is open. A phone could lie about `madeAt`, but that gains nothing: it only makes
the report end sooner.

## Profile

The Profile tab holds everything about a person, for that person only: names, activity, usual stations, own reports,
then the trust score with its history, badges and the leaderboard. The top button shows the score and opens the tab.

`GET /api/me` returns the score with its latest changes, each with the score before and after. The score fades with time
and is not stored, so `TrustService.history` works the steps out again from `trust_event`.

`GET /api/me/activity` counts the person's reports, answers and updates, and names the three stations most of their
reports are about. That says where somebody travels, so it is never on the card others see. `GET /api/me/reports` lists
the last 20 own reports, closed ones included.

## Badges and leaderboard

Both are worked out from `trust_event` when asked for, and never stored. They cannot drift from the real history, and
the daily credit limit and the penalties apply to them without extra code.

- Points are the credits of the last 30 days minus the penalties, so guessing often does not pay.
- **Nobody is listed unless they pick a name.** Leaving removes it. The same name is shown on the card
  behind their reports, and the app says so before they pick one.
- Moderators are left out, because their own word settles reports.
- Names that look official, such as "RPF Dadar", are refused.

Limit: a watcher could compare a listed person's points before and after a report settles and guess they took part.

## Why no PostGIS

The location check compares one phone with one known station, so a distance formula in Java is enough. PostGIS would
pay off for searching many points at once, for example "all reports within 2 km".

## Privacy

- Phone numbers are stored as an HMAC with a key kept outside the database.
- Coordinates are used for the check and dropped. Only the distance to the station is kept.
- A report does not say who made it. Signed-in users who tap its trust bar see a card with three things: the name the
  person picked (else "A commuter"), their level (new, trusted, moderator) and their badges. No score, account id, phone
  or location. It works only while the report is open, so nobody's past reports can be looked up.
- Somebody who picks a name can be followed by it from one open report to the next, stations included. Without a name
  this is much harder, though rare badges could still give a hint.

## Known limits

- A patient attacker with GPS spoofing can stay at one fake station and slowly build trust.
- Two trusted accounts working together can confirm a false report, and there is no way yet to overturn it.
- The schedule check is only as good as the timetable, which is sample data today.
- Behind a proxy, the per-IP limit needs `server.forward-headers-strategy` set, or all users share one IP.

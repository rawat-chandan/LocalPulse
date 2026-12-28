# API

All calls start with `/api` and use JSON. When the app runs, `/swagger-ui.html` lists them too, and you can try them there.

- **Account: yes** means you must send `Authorization: Bearer <token>`. You get the token from `verify` or `guest`.
- `line` is `western`, `central` or `harbour`. A station id looks like `dadar`, a train id like `W-UP-0900`.
- A **position** is `{ "lat": 19.0186, "lon": 72.8439, "accuracyM": 20 }`. It is used for the check and then dropped.
- Times of trains are minutes after midnight, so `540` is 9:00. A day lasts until 3 am, so `1470` is half past midnight.

## Sign-in

| Call | Account | What it does |
| --- | --- | --- |
| `GET /api/config` | no | Tells the web app which mode is running |
| `POST /api/auth/otp` | no | Sends a sign-in code. Body: `phone` like `+919876543210` |
| `POST /api/auth/verify` | no | Checks the code and returns a token. Creates the account if it is new. Body: `phone`, `code` |
| `POST /api/auth/guest` | no | Returns a token for a new guest account. Exists only on the public showcase |
| `GET /api/me` | yes | Your name, trust score, and the last 20 changes with the score before and after |
| `GET /api/me/activity` | yes | Counts of what you did, and the stations you report from most. Only for you |
| `GET /api/me/reports` | yes | Your last 20 reports, closed ones too |

```
curl -X POST localhost:8080/api/auth/otp -H 'Content-Type: application/json' -d '{"phone":"+919876543210"}'
curl -X POST localhost:8080/api/auth/verify -H 'Content-Type: application/json' -d '{"phone":"+919876543210","code":"123456"}'
```

In demo mode the first answer contains the code as `demoCode`.

## Reports

| Call | Account | What it does |
| --- | --- | --- |
| `GET /api/reports?line=&station=` | no | Live reports, most important first. `station` is optional |
| `POST /api/reports` | yes | Files a report, or adds your "yes" when the same one is already live |
| `POST /api/reports/{id}/edit` | yes | Changes your own report, within 15 minutes and before anyone answers. Body: `serviceId`, `platform`, `delayMinutes`, `waterLevel`, `note` |
| `POST /api/reports/{id}/delete` | yes | Takes back your own report, unless others confirmed it |
| `POST /api/reports/{id}/votes` | yes | Says yes or no to somebody else's report. Body: `stance` is `CONFIRM` or `DENY`, `position` |
| `GET /api/reports/{id}/why` | no | Shows how the result came about: weights on both sides and what is missing |
| `GET /api/reports/{id}/reporter` | yes | The card behind an open report: `name` (or `null`), `level` (`NEW`, `TRUSTED`, `MODERATOR`) and `badges`. Nothing else |
| `POST /api/reports/draft` | yes | Turns a sentence into a filled form. Saves nothing. Body: `text` |

Body of `POST /api/reports`:

| Field | Needed | Meaning |
| --- | --- | --- |
| `type` | yes | `DELAY`, `TRAIN_NOT_ARRIVED`, `CANCELLED`, `MEGA_BLOCK`, `PLATFORM_ISSUE`, `PLATFORM_CHANGE`, `WATERLOGGING`, `OTHER` |
| `lineId`, `stationId` | yes | Where |
| `serviceId` | for `TRAIN_NOT_ARRIVED` and `CANCELLED` | Which train |
| `platform` | for `PLATFORM_ISSUE` and `PLATFORM_CHANGE` | 1 to 20 |
| `waterLevel` | for `WATERLOGGING` | 1 beside the tracks, 2 on the tracks, 3 trains cannot pass |
| `delayMinutes` | no | 1 to 240 |
| `note` | no | At most 280 characters |
| `position` | no | Without it the report is saved but does not count |
| `madeAt` | no | When it was written, for reports sent later because there was no network |

The answer has the `status` (`UNVERIFIED`, `DISPUTED`, `VERIFIED`, `REJECTED`, `CLEARED`), `credibility` from 0 to 100, the
number of people on each side, and in `mine` whether your own answer counted.

## Stations and trains

| Call | Account | What it does |
| --- | --- | --- |
| `GET /api/lines` | no | All lines with their stations. `branch` is `null` on the part that all trains share |
| `GET /api/stations/{id}/departures?line=` | no | Next trains |
| `GET /api/stations/{id}/delays?line=` | no | Forecast: how late each of them will be, and why |
| `GET /api/stations/{id}/last-trains?line=` | no | The last train to each end of the line |
| `GET /api/stations/{id}/ac-trains?line=&to=` | no | Only AC trains still to come. `to` is optional, and adds when they arrive there: `ON_TIME`, `LATE`, `CANCELLED` or `UNKNOWN` |
| `GET /api/journeys?line=&from=&to=` | no | Trains between two stations, earliest arrival first, delays included |
| `GET /api/stations/{id}/platform-changes?line=` | no | Trains that come on another platform |
| `GET /api/lines/{id}/water` | no | Where the water is, and where trains may stop |

## Crowd, coaches and tickets

| Call | Account | What it does |
| --- | --- | --- |
| `GET /api/trains/{id}/crowd` | no | How full each coach is, and the emptiest one |
| `POST /api/crowd` | yes | Says how full a coach is. Body: `serviceId`, `stationId`, `coach`, `inCoach` (the one you are in), `level` 1 to 4, `position`. `coach` can be at most one away from `inCoach` |
| `GET /api/trains/{id}/coach?from=&to=&exit=&kind=` | no | The best coach to board. `exit` and `kind` are optional |
| `GET /api/stations/{id}/reserved-coaches?line=` | no | Where the ladies and disabled coaches stop |
| `GET /api/stations/{id}/queue` | no | How long the ticket queue is |
| `POST /api/stations/{id}/queue` | yes | Says how long it is. Body: `level` 1 to 4, `position` |

## SOS

| Call | Account | What it does |
| --- | --- | --- |
| `POST /api/sos` | yes | Alerts people nearby. Body: `position`, optional `serviceId` and `coach` |
| `GET /api/sos?station=` | yes | Open alerts within 5 km of a station, and your own |
| `POST /api/sos/{id}/responses` | yes | `kind` is `COMING` (needs a `position` within 5 km) or `CALLED` |
| `POST /api/sos/{id}/end` | yes | Ends it. Only for the sender or a moderator |

## Lost and found

| Call | Account | What it does |
| --- | --- | --- |
| `GET /api/lost?line=` | no | Open posts on a line |
| `POST /api/lost` | yes | New post. Body: `kind` (`LOST`, `FOUND`), `category`, `lineId`, `stationId`, `happenedOn`, `description`, optional `coach` |
| `POST /api/lost/{id}/messages` | yes | Writes to the owner. Body: `body`. Owners add `chatId` to choose whom to answer |
| `GET /api/lost/{id}/chats` | yes | The owner gets all conversations, others only their own |
| `POST /api/lost/{id}/returned` | yes | Closes the post. Only for the owner or a moderator |

## Badges and leaderboard

| Call | Account | What it does |
| --- | --- | --- |
| `GET /api/me/badges` | yes | Your badges and how far the next ones are |
| `GET /api/leaderboard` | no | Top 20 of the last 30 days, only people who picked a name |
| `POST /api/me/nickname` | yes | Joins with a `nickname`, or leaves with `null` |

## Live updates

`GET /api/stream?line=` keeps the connection open and sends server-sent events. An event only names what changed:
`report`, `crowd`, `queue`, `sos` or `lost`. The client then calls the matching `GET`.

## Errors

Most errors are JSON with a `detail` text that can be shown to people.

| Status | Meaning |
| --- | --- |
| 400 | Something in the request is wrong or missing |
| 401 | Not signed in, or the token has expired |
| 403 | A web page on another site tried to use the API |
| 404 | It does not exist, or it is not yours |
| 409 | Too late or in conflict, for example the report is already closed |
| 429 | Too many requests |

## Limits

| What | Limit |
| --- | --- |
| Sign-in codes | 3 per phone in 10 minutes, 20 per address in an hour, 5 tries per code |
| Guest accounts | 10 per address in an hour |
| Reports and answers | 30 in 10 minutes |
| Crowd readings | 20 in 10 minutes |
| Queue readings | 10 in 10 minutes |
| SOS | 3 a day |
| Answers to SOS | 20 in 10 minutes |
| Lost and found | 5 posts a day, 20 messages in 10 minutes |
| Name on the leaderboard | 5 changes a day |

## Inside only: the delay model

Only the app server calls this service. It is not reachable from the internet.

| Call | What it does |
| --- | --- |
| `POST /predict` | Up to 50 trains in, likely delay with reasons out |
| `GET /model` | What the model learned from, and its error compared with the simple guess |
| `GET /health` | Is it running? |

# What is stored where

LocalPulse uses two databases, plus a little storage on the phone.

| | PostgreSQL | Redis | Phone |
| --- | --- | --- | --- |
| Keeps | Everything that must last | Short-lived things | What only this person needs |
| For how long | Forever, unless deleted | Seconds to a day | Until sign-out or removal |
| If it is lost | Serious, needs a backup | People ask for a new sign-in code, nothing else | The person starts fresh |
| Why this one | Transactions, joins, rules in the schema | Very fast, deletes old entries by itself | Private, works offline |

**A simple rule:** would anyone miss it tomorrow? Then PostgreSQL. Otherwise Redis.

## PostgreSQL

### The main tables

```mermaid
erDiagram
    app_user ||--o| trust_profile : "current trust"
    app_user ||--o{ trust_event : "history"
    app_user ||--o{ evidence : answers
    report ||--o{ evidence : "yes and no"
    station ||--o{ report : at
    line ||--o{ report : on
    service |o--o{ report : "about a train"
    line ||--o{ line_station : has
    station ||--o{ line_station : "is on"
    line ||--o{ service : runs
    service ||--o{ service_stop : stops
    service ||--o{ crowd_reading : "how full"
    station ||--o{ queue_reading : "ticket queue"
    app_user ||--o{ sos_alert : raises
    sos_alert ||--o{ sos_response : "who helps"
    app_user ||--o{ lost_item : posts
    lost_item ||--o{ lost_chat : "one per person"
    lost_chat ||--o{ lost_message : contains
```

### People and trust

| Table | One row is | Worth knowing |
| --- | --- | --- |
| `app_user` | A person | Holds a hash of the phone, never the number. `nickname` is empty unless they joined the leaderboard. Others also see it on the card behind their reports |
| `trust_profile` | Someone's current trust | How often right and wrong, with old history fading |
| `trust_event` | One change of trust | Only added, never edited, so every score can be explained |

### Reports

| Table | One row is | Worth knowing |
| --- | --- | --- |
| `report` | One claim, such as "platform 3 blocked at Dadar" | Status, weight on each side, burst flags, when it runs out, and `author_id`, who may edit or delete it |
| `evidence` | One person's yes or no | One per person and report. Keeps the trust weight at that moment and the distance, not the location |

### Trains and stations

These come with the app and do not change while it runs. **Timetable, exits and coach positions are sample data.**

| Table | One row is |
| --- | --- |
| `line`, `station` | A line. A station with its Marathi name and location, and a Hindi name on the newer branches |
| `line_station` | A station's place on a line, in km, and the `branch` it is on |
| `service`, `service_stop` | A train, with `fast` and `ac`. The minute it stops at a station |
| `coach_layout`, `reserved_compartment` | What kind each coach is. Which coaches have a disabled compartment |
| `station_exit` | An exit, and the coach that stops beside it |

### Readings, SOS, lost and found

| Table | One row is | Worth knowing |
| --- | --- | --- |
| `crowd_reading` | "Coach 4 is half full" | `in_coach` is where the person was. Used for 45 minutes in the app, and later to train the delay model |
| `queue_reading` | "The ticket queue takes 10 minutes" | Used for 45 minutes |
| `sos_alert` | A call for help | Nearest station only. A unique index allows one open alert per person |
| `sos_response` | "I am coming" or "I called" | |
| `lost_item` | A lost or found thing | Hidden after 14 days |
| `lost_chat`, `lost_message` | A private conversation. A message in it | |

### Views and functions

They hold no data. They keep one rule in one place when several parts need it.

| Name | Used for |
| --- | --- |
| `warning_report` | Which reports may raise a platform or water warning |
| `delay_reports_before`, `water_before` | What was known at a given minute, for the live forecast and for training |
| `delay_observation` | How late trains really were. The model learns from this |

Flyway creates and changes all tables with the numbered files in `server/src/main/resources/db/migration`. An old file is
never edited, because it has already run somewhere. A change is always a new file.

## Redis

| Key | Holds | Lives for |
| --- | --- | --- |
| `otp:<phone hash>` | Hash of the sign-in code, and the number of tries | 5 minutes, or until it is used |
| `rate:<what>:<who>` | How often someone did something | 10 minutes to a day |
| `delay:<line>:<station>` | The last forecast | 2 minutes |
| `localpulse:live` | A channel, not stored: "reports changed on Western" | A moment |

**Why not keep the codes in PostgreSQL?** It would work, but we would have to delete old ones ourselves. Redis does it alone.

**Why is the forecast cached?** Everyone at Dadar asks about the same trains. One answer from the model serves them all.

## On the phone

| What | Why there |
| --- | --- |
| Sign-in token | Sent with every call. Removed on sign-out |
| Chosen line and station | So the app opens where you left it |
| Reports waiting for a network | Sent later. Removed once sent |
| Last answers and the app itself | To open without a network. Never SOS, chats or your profile |
| Last train reminder | The server has no need to know when you go home |

## The delay model

The Python service has no database. Its trained model is a file in its own folder, saved as JSON. Once a night it
reads `delay_observation` from PostgreSQL.

## Where does it go? Some examples

| You do this | PostgreSQL | Redis |
| --- | --- | --- |
| Ask for a code | Nothing | `otp:`, `rate:` |
| Enter the code | `app_user`, if you are new | `otp:` is deleted |
| Report a delay | `report`, `evidence` | `rate:`, live event |
| Say "I see it too" | `evidence`, and when it settles `report`, `trust_event`, `trust_profile` | `rate:`, live event |
| Open the app | Read only | `delay:` |
| Send an SOS | `sos_alert` | `rate:`, live event |

## What is never stored

- Your phone number. Only a hash made with a secret key that is not in the database.
- Your exact location. Only the distance to the station.
- Your voice. The browser turns it into text before the app sees it.

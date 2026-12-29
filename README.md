# Train tracker

**Flightradar24, but for Indian trains.** See every train running in the country, follow one on Google Maps, and save your own
trip to know when it reaches your station.

[![CI](https://github.com/dheerajbr46/train-tracker/actions/workflows/ci.yml/badge.svg)](https://github.com/dheerajbr46/train-tracker/actions/workflows/ci.yml)

![A real Vande Bharat near Mahbubnagar on Google Maps, 15 minutes late, with its next stop, platform and halt time](docs/real-train.jpg)

*A real train: 20704 Yesvantpur to Kacheguda Vande Bharat, on 24 December 2026.*

[Try it](#try-it) · [What it does](#what-it-does) · [How it works](#how-it-works) · [Design decisions](#design-decisions) · [Status and roadmap](#status-and-roadmap)

![A day of trains moving across India, played back in seconds](docs/replay.gif)

*Part of a day played back, with demo trains on a plain background. With a Google Maps key, the real map appears.*

**[Watch the full demo](docs/walkthrough.mp4)** (4 minutes, no sound): every feature, with demo trains sped up on a simple map.

## Why this exists

Flightradar24 makes following a flight a pleasure: open the map, tap a plane, and you know everything. Checking a train in
India usually means a list of stations, and often more than one site or app to get the whole picture.

This project brings that map-first experience to trains, and answers what a passenger really wants to know:

- Where is my train right now, and how sure are we?
- When will it reach **my** station, and on which platform?
- When will I arrive, and roughly what does a ticket cost?
- Something went wrong with my train. What do I do now?

It is also a place to practise good engineering: starting small, keeping the design simple, and testing the parts that matter.

## What it does

**On the map**
- Shows the trains near you if you share your location, or all of India if you don't. Many trains appear as small arrows in
  their direction of travel, and turn into each train's own icon as you zoom in. "Train types" explains them all. Point at one for its name, and tap to open it.
- Shows only the kinds you choose, such as Vande Bharat or city locals.
- Moves a train smoothly along its real route, at its real speed. Light runs along the track ahead of a moving train, so you
  can see it's running even when zoomed out.
- Gives each of 27 kinds of train [its own icon](docs/train-icons.png), from Vande Bharat to suburban locals.
- Labels the next station with the time, expected platform and halt. Tap the train or any other station for more.

**All of India**
- Counts what's running now, kind by kind.
- Replays the last 24 hours on the map.
- Lists cancelled, diverted and rescheduled trains, and every train in the timetable.
- Shows what a ticket costs in each class. Prices worked out from the distance are marked "about"
  ([how](docs/fares.md)), and for real trains you can check the exact one.

**For your own journey**
- Save a train with your boarding station and destination. The app counts down to your station, then to your destination.
- **Warns that your train will probably start late**, and shows why: the train that likely becomes yours is still on its way,
  and here is where it is.
- **Sends alerts** when there is something to do or decide: cancelled, running late, platform changed, time to set off, and
  your stop is next. They can arrive as phone notifications while the app is closed.
- **Tells you what you can claim** for a late, cancelled or diverted train, how, and until when.
- Finds other trains to the same place, and shares your trip as a link that needs no account.
- Finished trips move to your history, with the real departure and arrival times.

**For any station or train**
- Search a station for its live arrivals and departures.
- See how late a train usually is at each stop.

**Honest about what it knows**
- Every position is marked live, estimated or without recent signal, with the age of the last report.
- History never shows a time that wasn't reported.
- A late start is called likely, because no source says which train becomes which.

| On a computer | On a phone: a replay, a train and its ticket prices |
|---|---|
| ![Map of India with hundreds of trains, and a panel counting them by kind](docs/all-trains.jpg) | ![Three phone screens: the replay, a followed train, and ticket prices](docs/phone.jpg) |

![Three phone screens: a warning that a train will probably start late, what a passenger can claim, and a station's live board](docs/help.jpg)

![Three phone screens following a trip from Warangal to Khammam: waiting, on board, and in the history](docs/my-trips.jpg)

*Demo trains on a plain background.*

## Try it

You need Java 21, Maven, Node 22 and a Google Maps key. **No railway data key is needed:** it starts with made-up demo trains.

1. **Get a free [Maps Demo Key](https://developers.google.com/maps/demo-key)** from Google. It needs a personal Google account, but
   no billing. A standard Maps JavaScript API key works too.
2. **Start the backend:**
   ```
   cd backend
   mvn spring-boot:run
   ```
3. **Start the frontend** in a second terminal:
   ```
   cd frontend
   cp .env.example .env.local     # then paste your key into .env.local
   npm install
   npm run dev
   ```
4. Open http://localhost:5173 and pick a train.

Demo time runs 20 times faster than real life. Change `clock-rate` in `backend/src/main/resources/application.yml` to 60 to see a
whole trip in minutes, or to 1 for real speed.

**On your phone:** on the same Wi-Fi, run `npm run dev -- --host` and open the "Network" address it prints. Sharing your location
and installing it like an app need `https`, so those work once it is hosted.

**Put it online:** [one Docker image, free to host with demo trains](docs/hosting.md).

**Tests:** `mvn verify` in `backend`, and `npm test` in `frontend`.

### With real trains

Get a free key from [RailRadar](https://railradar.in), then start the backend like this. The first line waits for you to paste
the key, and keeps it out of your terminal history:

```
read -rs RAILRADAR_API_KEY && export RAILRADAR_API_KEY
TRACKER_SOURCE=railradar mvn spring-boot:run
```

The free plan is small, so see [how many requests it uses](docs/real-trains.md), especially before saving trips.

## How it works

```
TrainDataProvider -> PositionEstimator -> LiveUpdates (SSE) -> TrainMotion -> Google Maps
last known report    where is it now?     every 2 seconds      every frame
                            |
                            +-> TripService: what does this mean for my trip?
```

- **Reports arrive minutes apart.** The backend turns the latest one into a delay, assumes the train stays that late, and reads
  its current position off the timetable.
- **The browser fills in every frame.** A train never passes its next stop without a report, and small backward corrections make
  it wait instead of reversing.
- **Trips are followed on the server**, so they carry on with the app closed:
  upcoming → on the way to you → at your station → on board → completed.

| Folder | What it holds |
|---|---|
| `backend/.../domain`, `tracking` | Trains, timetables and position estimates. Plain Java |
| `backend/.../trips` | Saved trips, their stages and storage |
| `backend/.../explore`, `fares` | The whole country at once, and typical ticket prices |
| `backend/.../start` | Which train becomes yours, and whether it's late |
| `backend/.../alerts`, `push` | What to tell travellers, and getting it onto their phones |
| `backend/.../stations` | Station boards and other trains |
| `backend/.../simulation`, `railradar` | The two data sources: demo and real |
| `backend/.../api` | REST and the live stream |
| `frontend/src/map` | Everything that touches Google Maps |
| `frontend/src/explore` | The replay |
| `frontend/src/tracking`, `trips` | Smooth motion, live updates and wording |
| `frontend/src/components`, `icons` | The panel, search, trip screens and train icons |

Trips are stored in `backend/data`, with nothing to install. To host the app, use PostgreSQL by setting `TRIPS_DB_URL` (such as
`jdbc:postgresql://host:5432/trips`), `TRIPS_DB_USER` and `TRIPS_DB_PASSWORD`.

## Design decisions

| Decision | Why |
|---|---|
| Say how fresh each position is | A guess that looks like a fact makes people miss trains |
| One backend app, not microservices | One team and one job. Splitting it now would add work without solving a problem |
| Core logic in plain Java, Spring only at the edges | The rules about trains can be tested without starting a server |
| One interface for train data | Demo and real trains are interchangeable, and a new source doesn't touch the map or the screens |
| Ask for data more often near stations | That is when it matters. In the middle of a long run, the estimate barely changes |
| Fetch each train once, however many people watch it | Requests are limited and cost money |
| Draw crowds of trains on one canvas | Hundreds of separate map markers would stutter |
| Make the replay from positions already fetched | It costs no extra requests, and shows only what was really recorded |
| Server-sent events for one train, polling for the map | A followed train needs a steady stream. A map of many only needs a refresh every few seconds |
| Location stays in the browser | The server only learns which part of the map is on screen, to about a kilometre |
| Guess the incoming train from the numbering of pairs, then check the stations | 12723 usually comes back as 12724. If it doesn't end where yours starts, nothing is shown |
| Each alert is sent once, and again only if it gets clearly worse | People switch off an app that chatters |
| Web push written on Java's own cryptography, tested against the standard's example | No extra library, and alerts work on iPhone and Android without an app store |
| A random key instead of accounts, stored only as a hash | Private trips without a sign-up. Accounts can come when people need their trips on two devices |
| A file database by default, PostgreSQL for hosting | Anyone can run it without setup. The tests run on both |

**Built with** Java 21, Spring Boot, React, TypeScript, Vite and Google Maps.

## Status and roadmap

| Part | State |
|---|---|
| **Phase 1:** real trains on a real map | Working. Accuracy still to be measured |
| **Phase 2:** my trips and history | Working on demo trains. Still to be tried on real ones |
| **Phase 3:** all of India, replay and prices | Working on demo trains. Still to be tried on real ones |
| **Phase 4:** late starts, alerts, claims, stations, sharing | Working on demo trains. Notifications still to be tried on real phones |

**Next**
1. **Try everything on real trains**, and compare predicted and actual arrivals of 5 to 10 trains with the official enquiry
   service.
2. **Host it.** It is [packaged and ready](docs/hosting.md), and will then install like an app on iPhone and Android.
3. **Your coach's position** on the platform.
4. **A proper history page:** distance, hours on trains and how late they were.
5. **More kinds of transport**, such as city buses and flights.

**Known limits**
- Delays are assumed to stay the same. The app doesn't predict that a train will catch up.
- Late starts are only noticed for trains numbered in pairs, and the railways can swap trains at any time.
- Alerts arrive like a message, so they can't replace an alarm clock.
- With real trains, the replay covers only the times when somebody had the map open, and starts again when the backend restarts.
- Trips belong to the browser that saved them. They don't show on other devices, and clearing its data loses them.
- Trips are only followed while the backend is running.

## Please note

This is an independent project, not connected with Indian Railways, RailRadar or Google. Times, delays, platforms and
prices can be wrong or out of date, so always check with the station before travelling, and the price on IRCTC.

# Train tracker

**Flightradar24, but for Indian trains.** See the trains running around you on Google Maps, tap one, and follow it to its
next station, with the expected platform, the halt time and how late it is.

[![CI](https://github.com/dheerajbr46/train-tracker/actions/workflows/ci.yml/badge.svg)](https://github.com/dheerajbr46/train-tracker/actions/workflows/ci.yml)

- [Why this exists](#why-this-exists)
- [What it does](#what-it-does)
- [Status](#status)
- [Demo](#demo)
- [Run it](#run-it)
- [Use real trains](#use-real-trains)
- [How it works](#how-it-works)
- [Design decisions](#design-decisions)
- [Roadmap](#roadmap)

## Why this exists

Flightradar24 makes following a flight a pleasure: open the map, tap a plane, and you know everything. Checking a train in
India usually means a list of stations, and often more than one site or app to get the whole picture.

This project brings that map-first experience to trains. It aims to answer what a passenger really wants to know:

- Where is my train right now, and how sure are we?
- When will it reach my station, and on which platform?
- How long will it stop there?

It is also a place to practise good engineering: starting small, keeping the design simple, and testing the parts that matter.

## What it does

- **Trains around you:** share your location to see nearby trains, closest first. If you don't, you see all of India.
- **Smooth live tracking:** the train glides along its route, and **Follow train** keeps it in view. Light
  runs along the track ahead of a moving train, so you can see it's running even when zoomed out.
- **An icon for every kind of train:** 27 types, from Vande Bharat and Duronto to passenger and suburban trains.
- **Station details:** time, expected platform and halt for each stop ahead, with a reminder to check the station boards.
- **Train card:** tap the train itself for its name, route, speed and delay, in a card that moves along with it.
- **Labels on the map:** the next station is labelled as the train approaches. Tap any other station to see its details.
- **Honest positions:** each one is marked live, estimated or without recent signal, and shows how old the last report is.
- **Search** by train number, name or station, with a link you can share for each train.
- **Phone, desktop and dark mode.**

## Status

**Phase 1 is complete:** real trains on a real map. It starts with **made-up demo trains**, so anyone can try it without a
railway data key.

| Part | State |
|---|---|
| Demo trains, map screens, search, icons, labels | Built and tested |
| Position and delay logic | Built, with unit tests |
| Google Maps | Working, with a real key |
| Real trains through RailRadar | Working. Accuracy against the official enquiry service is still to be measured |
| Watchlist and alerts | Planned |

## Demo

A real train, 20704 Yesvantpur to Kacheguda Vande Bharat, followed on 24 December 2026:

![A Vande Bharat near Mahbubnagar on Google Maps, 15 minutes late, with its next stop, platform and halt time](docs/real-train.jpg)

The pictures below use demo trains, and were taken before the station board got labels for each time.

| All running trains | Next station, with platform and halt |
|---|---|
| ![Map of India with many trains on it](docs/all-trains-map.png) | ![A train approaching Jangaon, with labels on two stations](docs/station-label.png) |

<img src="docs/station-label-phone.png" width="300" alt="The app on a phone, following a train that is five minutes from Jangaon">

**[Watch the walkthrough](docs/walkthrough.mp4)** (1 min 47 s, no sound). It is from an early version,
before the map of all trains, station labels and train card.

These use a plain placeholder background. With a Google Maps key, the real map appears instead.

Every kind of train has its own icon:

![Icons for 27 kinds of train and a plain one for the rest](docs/train-icons.png)

## Run it

You need Java 21, Maven and Node 22.

1. **Get a Google Maps key.** In Google Cloud, create a project with billing, enable *Maps JavaScript API*
   and create an API key. Restrict the key to that API and to `http://localhost:5173/*`. Set a daily quota too,
   so a mistake can't run up a bill.
2. **Start the backend:**
   ```
   cd backend
   mvn spring-boot:run
   ```
3. **Start the frontend** in a second terminal:
   ```
   cd frontend
   cp .env.example .env.local     # paste your key into .env.local
   npm install
   npm run dev
   ```
4. Open http://localhost:5173 and pick any train on the map.

Demo time runs 20 times faster than real life. Change `tracker.simulation.clock-rate` in
`backend/src/main/resources/application.yml` to 1 to see real speed.

## Use real trains

1. Get a free key at https://railradar.in. The free plan has 500 requests a month and is for non-commercial use only.
2. Start the backend with the real source:
   ```
   export RAILRADAR_API_KEY=your-key
   TRACKER_SOURCE=railradar mvn spring-boot:run
   ```

| What happens | Requests used |
|---|---|
| Loading the list of trains, once a day | 1 |
| Opening a train for the first time that day | 2 |
| Keeping the map of all trains open, however many people do | 1 every 5 minutes |
| Watching a train within 10 minutes of a station | 1 every 2 minutes |
| Watching a train between stations | 1 every 5 minutes |
| Watching a train more than 30 minutes from a station | 1 every 10 minutes |

Several people watching the same train share its requests. Trains that stop every few minutes stay at 1 every 5 minutes.
Nothing is requested for a train once it has arrived, apart from a check every 3 hours for its next run, or while the page
is in the background.

Stay on demo data while working on screens, and switch to real data only to check real trains.
**Going live:** upgrade the RailRadar plan and set `RAILRADAR_REFRESH_NEAR`,
`RAILRADAR_REFRESH_NORMAL`, `RAILRADAR_REFRESH_FAR` and `RAILRADAR_MAP_REFRESH_EVERY` lower. No code changes.
The day's cache is in memory, so each backend restart loads it again.

**Still to confirm with real trains:** the RailRadar docs don't say whether `distanceFromOriginKm` is the train's own distance
or its last station's. `MappedTrain.journey` assumes the train's own. If trains lag behind between stations, change it there.

**Also check the map of all trains.** It uses a RailRadar feed they call "legacy", so it could be withdrawn. Its docs don't
define the minute fields, so `toMapTrain` assumes they count from the train's first departure. If trains sit at stations
instead of moving between them, that is the place to look. If the feed goes away, search and single trains still work.

Tests: `mvn verify` in `backend`, `npm test` in `frontend`.

## How it works

```
TrainDataProvider -> PositionEstimator -> LiveUpdates (SSE) -> TrainMotion -> Google Maps
last known report    where is it now?     every 2 seconds      every frame
```

- **The backend** turns the last report into a delay, assumes the train stays that late, and reads the
  current position off the timetable.
- **The browser** moves the train smoothly between updates. It never passes the next stop on its own,
  and small backward corrections make it wait instead of reversing.
- **Every position is labelled:** live (reported in the last 5 minutes), estimated (up to 20), or no recent signal.

**The home map** shows up to 150 trains in the visible area, best-known kinds first. Location stays in the browser: the server
only receives the edges of the visible map, rounded to about a kilometre.

**Station labels** appear on the map for the station a train is heading for, and for any station you tap. Platform and halt
are added in the last 10 minutes, and the platform is hidden when there has been no recent report.

**Platforms and halts** come from the timetable, replaced by the live platform when RailRadar sends one.

## Where things are

| Folder | What it holds |
|---|---|
| `backend/.../domain` | Trains, stops, timetable. Plain Java |
| `backend/.../tracking` | Position estimates, and the `TrainDataProvider` interface. Plain Java |
| `backend/.../simulation` | The demo data source |
| `backend/.../railradar` | The real data source |
| `backend/.../api` | REST and live stream |
| `frontend/src/map` | Everything that touches Google Maps |
| `frontend/src/icons` | One icon per train type. Colours and codes are in `trainTypes.ts` |
| `frontend/src/tracking` | Smooth motion, live connection, labels |

## Design decisions

| Decision | Why |
|---|---|
| Estimate positions between reports | Trains don't broadcast their position publicly as planes do, so reports are minutes apart. The timetable and the last known delay fill the gaps |
| Say how fresh each position is | A guess that looks like a fact makes people miss trains |
| One backend app, not microservices | One team and one job. Splitting it now would add work without solving a problem |
| Core logic in plain Java, Spring only at the edges | The rules about trains can be tested without starting a server |
| One interface for train data | Demo and real trains are interchangeable, and a new provider doesn't touch the map or the screens |
| Server-sent events for one train, polling for the map | A followed train needs a steady stream. A map of many trains only needs a refresh every few seconds |
| Each train is fetched once, however many people watch it | Data requests are limited and cost money |
| Google Maps | Familiar to nearly everyone, with stations and roads already in place |
| Location stays in the browser | The server doesn't need to know where anyone is, only which part of the map is on screen |

**Built with:** Java 21, Spring Boot, React, TypeScript, Vite and Google Maps.

## Adding another data source

Implement `TrainDataProvider` and add it to `TrackingConfiguration`. It is asked for each watched train every couple of
seconds, so it must answer from a cache, as `RailRadarTrainDataProvider` does.

## Known limits

- Delays are assumed to stay the same. The app does not predict recovery.
- Passed stops show scheduled times, because actual times are not stored yet.
- Live viewers are held in memory, so this runs as a single server.
- With RailRadar, search covers train numbers and names but not stations, to save requests.
- A train with an unrecognised type gets a plain grey icon.

## Roadmap

1. **Measure accuracy:** compare predicted and actual arrivals for 5 to 10 trains with the official enquiry service.
2. **Watchlist and boarding alerts**, described below.
3. **Leave-by reminders:** when to set off for the station, based on where the train is.
4. **Missed train help:** later stations where you could still catch it, and other ways to travel.
5. **Trip history** for the journeys you have made.
6. **More kinds of transport**, such as city buses and flights, once trains work well.

### Next: watchlist

Save a train for a future date, with an optional boarding station, and get updates such as "left Warangal",
"approaching Khammam" and "20 minutes from your station, platform 2".

- **Events, not positions:** a background job compares each new position with the last one and emits "left", "approaching"
  and "platform changed" once each. The boarding station only decides which events matter and when.
- **Storage:** this is the first feature that needs a database (PostgreSQL), for saved trips and sent alerts.
- **Notifications:** web push needs each person's permission, and on iPhone the app must first be added to the home screen.
- **Request budget:** tracking one 8-hour journey every 5 minutes takes about 96 requests, so start checking only
  shortly before the train is due at the boarding station.

## Data and affiliation

This is an independent project, not connected with Indian Railways, RailRadar or Google. Times, delays and platforms can be
wrong or out of date, so always check with the station before travelling.

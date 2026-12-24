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
- **My trips:** save the train you're taking with your boarding and destination stations. The app counts down to your station,
  then to your destination, and moves the trip to your history with the real times.
- **On your phone:** add it to the home screen on iPhone or Android and it opens like an app.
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
| My trips: stages and history | Built and tested on demo trains. Real trains still to be tried |
| Alerts | Planned |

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

## My trips

Open a train and choose **Add to my trips**. A trip then moves through these stages by itself, even with the app closed:

**upcoming → on the way to you → at your station → on board → past trips**

- **Following starts 3 hours before you board** and ends at your destination. With real trains it costs up to about 10 requests
  an hour, so a five-hour journey takes roughly 80 of the free plan's 500.
- **History only keeps times that were really reported.** If an arrival was never reported, it says so.
- **There are no accounts yet.** Each browser has its own secret key, so trips saved on your phone don't show on your laptop.
  Clearing the browser's data loses access to them.
- **The backend has to be running** for trips to be followed. On a laptop, that means awake with the backend started.

Trips are stored in `backend/data`, with nothing to install. To host the app, use PostgreSQL by setting `TRIPS_DB_URL`
(such as `jdbc:postgresql://host:5432/trips`), `TRIPS_DB_USER` and `TRIPS_DB_PASSWORD`.

## Try it on your phone

With your phone and computer on the same Wi-Fi, start the frontend with `npm run dev -- --host` and open the "Network" address
it prints. Location and adding it as a full app need `https`, so those only work once it is hosted.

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
| `backend/.../trips` | Saved trips: stages, history and storage |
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
| Trips are followed on the server | They have to progress while the phone is locked or the app is closed |
| A random key instead of accounts, stored only as a hash | Private trips without a sign-up. Accounts can come when people need the same trips on two devices |
| A file database by default, PostgreSQL for hosting | Anyone can run it without setup. The tests run on both |
| Location stays in the browser | The server doesn't need to know where anyone is, only which part of the map is on screen |

**Built with:** Java 21, Spring Boot, React, TypeScript, Vite and Google Maps.

## Adding another data source

Implement `TrainDataProvider` and add it to `TrackingConfiguration`. It is asked for each watched train every couple of
seconds, so it must answer from a cache, as `RailRadarTrainDataProvider` does.

## Known limits

- Delays are assumed to stay the same. The app does not predict recovery.
- Passed stops show the real time when it was reported, and the timetable otherwise.
- A cancelled train isn't recognised yet. Its trip closes 3 hours after it should have arrived.
- Live viewers are held in memory, so this runs as a single server.
- With RailRadar, search covers train numbers and names but not stations, to save requests.
- A train with an unrecognised type gets a plain grey icon.

## Roadmap

1. **Measure accuracy:** compare predicted and actual arrivals for 5 to 10 trains with the official enquiry service.
2. **Alerts for saved trips** on iPhone and Android: running late, approaching your station, platform changed, destination soon.
3. **Hosting it**, so it works away from home and can be installed as an app.
4. **A proper history page:** distance, hours on trains and how late they were.
5. **Leave-by reminders:** when to set off for the station, based on where the train is.
6. **Missed train help:** later stations where you could still catch it, and other ways to travel.
7. **More kinds of transport**, such as city buses and flights, once trains work well.

## Data and affiliation

This is an independent project, not connected with Indian Railways, RailRadar or Google. Times, delays and platforms can be
wrong or out of date, so always check with the station before travelling.

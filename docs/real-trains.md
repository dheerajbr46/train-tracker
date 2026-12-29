# Using real trains

Real positions, timetables and platforms come from [RailRadar](https://railradar.in/docs).

## How many requests it uses

The free plan has 500 requests a month and is for non-commercial use only.

| What happens | Requests |
|---|---|
| Loading the list of trains | 1 a day, or 2 if the full list fails |
| Opening a train for the first time that day | 2 |
| Showing the map of all trains | 1 every 5 minutes |
| Opening All India | 1 for cancellations, at most every 30 minutes, besides the map of all trains |
| Replaying the last 24 hours | None. It uses the maps already fetched |
| "Check price" for one class | 1, then none for that journey for a day |
| Opening a station's board | 1 every 5 minutes, plus 1 a day for the list of stations |
| Looking for other trains | 1 or 2, then none for that journey for 15 minutes |
| "Is it usually late?" | 1 a day for each train |
| Checking for a late start | 2 for the incoming train, then 1 every 15 minutes |
| Following a train within 10 minutes of a station | 1 every 2 minutes |
| Following a train between stations | 1 every 5 minutes |
| Following a train more than 30 minutes from a station | 1 every 10 minutes |

- Everyone watching the same train shares its requests.
- Trains that stop every few minutes, such as suburban ones, stay at 1 every 5 minutes.
- After a train arrives, it is only checked every 3 hours, for its next run.
- The map and an open train stop using requests while the page is in the background. **Saved trips don't:** they are
  followed from 3 hours before boarding until the destination, for as long as the backend runs. A five-hour journey takes
  roughly 80 requests. On top of that come up to 21 for cancellations, looked up every 2 hours from a day before and every
  half hour in the last 6 hours, and up to 26 for the incoming train in the 6 hours before yours starts.
- **All India keeps the map of all trains going**, so an hour with it open takes 12 requests.
- The day's train list and timetables are kept in memory, so restarting the backend loads them again.

Use demo trains while working on screens, and real ones only to check real behaviour.

## Moving to a paid plan

Upgrade the plan, then set shorter times. No code changes are needed.

| Variable | Default |
|---|---|
| `RAILRADAR_MAP_REFRESH_EVERY` | `5m` |
| `RAILRADAR_REFRESH_NEAR` | `2m` |
| `RAILRADAR_REFRESH_NORMAL` | `5m` |
| `RAILRADAR_REFRESH_FAR` | `10m` |

RailRadar's terms don't allow building a competing data service without their written agreement, so ask them before launching.

## Still to confirm

RailRadar's documentation leaves these open. If something looks wrong, start here.

- **Distance:** it isn't clear whether `distanceFromOriginKm` is the train's own distance or its last station's.
  `MappedTrain.journey` assumes the train's own. If trains lag behind between stations, change it there.
- **Map of all trains:** it uses a feed RailRadar calls "legacy", which could be withdrawn. The meaning of its minute fields is
  assumed in `RailRadarTrainDataProvider.toMapTrain`. If trains sit at stations instead of moving between them, look there.
  Without the feed, search and single trains still work.
- **All India:** the list of trains, cancellations and prices follow RailRadar's documentation, but haven't been tried with a real
  key yet. If the full list of trains fails, the app falls back to numbers and names.
- **Late starts:** RailRadar doesn't say which train becomes which, so `TrainPairs` goes by the numbering. If warnings turn out
  wrong for some trains, look there.
- **Alerts, stations, other trains and usual delays** follow RailRadar's documentation, but haven't been tried with a real key yet.
- **Platforms:** it isn't stated whether they are expected or confirmed, so the app always says to check the station boards.

## Adding another data source

Implement `TrainDataProvider` and add it to `TrackingConfiguration`. It is asked for each followed train every couple of
seconds, so it must answer from a cache, as `RailRadarTrainDataProvider` does.

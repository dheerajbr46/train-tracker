# Putting it online

The [Dockerfile](../Dockerfile) builds the pages and the backend into one image, so it runs on any host that takes Docker.

## On Render, free

1. Sign in at [render.com](https://render.com) with GitHub.
2. Choose **New > Blueprint** and pick this repository. Render reads [render.yaml](../render.yaml).
3. Paste your Google Maps key when it asks. The page gets it, so anyone can see it. In Google Cloud, restrict it to the
   Maps JavaScript API and to your `https://….onrender.com/*` address. Check that Google allows your kind of key on a public site.
4. Open the address Render gives you. On a phone, use "Add to Home Screen" to install it.

After that, every change to `main` goes online by itself once its checks pass.

**The free plan** sleeps after 15 minutes without visitors and takes about a minute or more to wake, so open the page shortly before
showing it to anyone. It also forgets saved files, so trips disappear when it sleeps or restarts.

## Before switching it to real trains

It starts with demo trains on purpose. To switch, set `TRACKER_SOURCE` to `railradar` and add `RAILRADAR_API_KEY` in the
service's environment settings, never in a file here. First consider:

- **Requests:** visitors share one quota. The free 500 a month last about 40 hours of the map being open.
- **Permission:** RailRadar's free plan is for non-commercial use, and competing data services need their written agreement.
- **Notifications:** set `PUSH_CONTACT` to your email address, as `mailto:you@example.com`, so Apple and Google can reach you.
  They need `https`, which Render provides, and on an iPhone the app has to be on the Home Screen.
- **Trips and alerts:** set up PostgreSQL with `TRIPS_DB_URL`, `TRIPS_DB_USER` and `TRIPS_DB_PASSWORD`, or they will be lost. They are also
  followed only while the service is awake, so it needs a plan that doesn't sleep.

## On your own computer

```
docker build --build-arg VITE_GOOGLE_MAPS_API_KEY=your-key -t train-tracker .
docker run -p 8080:8080 train-tracker
```

Then open http://localhost:8080.

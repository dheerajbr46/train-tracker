# Where the prices come from

**With real trains**, "Check price" asks RailRadar for the fare of the train's next departure. That uses one request, and the
answer is kept for a day.

**Prices marked "about"** are worked out in `FareEstimator` from the distance. It draws straight lines between fares published
for real journeys, so it's a guide and not a quote. Prices are for one adult, with charges and tax, and without Tatkal, dynamic
pricing or concessions.

| Kinds | Based on |
|---|---|
| Superfast, Sampark Kranti, Mahamana, Jan Shatabdi | Secunderabad to New Delhi ([ixigo](https://www.ixigo.com/by-train-rail/hyderabad-to-new-delhi-by-train), December 2026), Patna to Howrah and New Delhi ([Bihar Say](https://biharsay.com/2025/12/26/patna-to-delhi-kolkata-train-fare-increased/), [Patna Press](https://patnapress.com/rail-fare-hike-delhi-mumbai-kolkata-sleeper-general/), after the increase of 26 December 2025). General class: [erail](https://erail.in/train-fare/12723) and [KKN Live](https://kknlive.com/en/bihar-news/train-fare-hike-in-bihar-ticket-prices-to-increase-for-long-distance-travel/) |
| Mail/Express, Intercity, Antyodaya | The same, without the superfast charge |
| Rajdhani, Duronto | Secunderabad to New Delhi Rajdhani, per km. Nothing is shown under 500 km |
| Vande Bharat | ₹2.19 per km for 300 to 400 km ([Lok Sabha reply](https://telanganatoday.com/vande-bharat-ac-fare-just-rs-2-19-per-km-ashwini-vaishnaw)), Visakhapatnam to Secunderabad, New Delhi to Varanasi and to Patna, as reported in the news |
| Vande Bharat Sleeper | [Official rates per km](https://www.businesstoday.in/latest/trends/photo/vande-bharat-costs-rs2-19-a-km-ordinary-class-20-paise-what-indias-trains-charge-per-km-567077-2026-11-12), for at least 400 km |
| Passenger, MEMU, DEMU, suburban | 20 paise per km in ordinary class (same source), at least ₹10, or ₹5 on suburban trains |
| Shatabdi, Tejas, Gatimaan, Humsafar, Garib Rath, Amrit Bharat, specials and others | No estimate, because no published fare was found to base one on |

Weak spots: some Vande Bharat fares are from 2019 to 2023, the shortest Vande Bharat and AC distances and some charges are filled
in by judgement, and fares beyond 1,700 km continue the last line. When fares are revised, update the points in `FareEstimator`.

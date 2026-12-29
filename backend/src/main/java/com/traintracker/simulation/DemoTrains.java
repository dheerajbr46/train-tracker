package com.traintracker.simulation;

import com.traintracker.domain.GeoPoint;
import com.traintracker.domain.Stop;
import com.traintracker.domain.Train;
import com.traintracker.domain.TrainType;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

/**
 * Invented trains between real stations across India, with at least one of every type. Numbers, names and timings are made up, coordinates are
 * approximate, and the line is a smooth curve through the stations rather than the surveyed track.
 */
final class DemoTrains {

    private static final Duration HALT = Duration.ofMinutes(3);
    private static final int CURVE_STEPS = 24;

    private record Station(String code, String name, double lat, double lng) {
        GeoPoint point() {
            return new GeoPoint(lat, lng);
        }
    }

    /** Long-distance routes across the country. */
    private static final List<List<Station>> MAIN_LINES = List.of(
            List.of(new Station("SC", "Secunderabad", 17.4337, 78.5016),
                    new Station("BG", "Bhongir", 17.5106, 78.8889),
                    new Station("ZN", "Jangaon", 17.7256, 79.1520),
                    new Station("KZJ", "Kazipet", 17.9780, 79.5080),
                    new Station("WL", "Warangal", 17.9729, 79.6060),
                    new Station("MABD", "Mahabubabad", 17.5985, 80.0020),
                    new Station("DKJ", "Dornakal", 17.4440, 80.1500),
                    new Station("KMT", "Khammam", 17.2473, 80.1436),
                    new Station("MDR", "Madhira", 16.9180, 80.3640),
                    new Station("BZA", "Vijayawada", 16.5180, 80.6190)),
            List.of(new Station("NDLS", "New Delhi", 28.6430, 77.2220),
                    new Station("MTJ", "Mathura", 27.4800, 77.6730),
                    new Station("KOTA", "Kota", 25.2230, 75.8810),
                    new Station("RTM", "Ratlam", 23.3400, 75.0500),
                    new Station("BRC", "Vadodara", 22.3110, 73.1810),
                    new Station("ST", "Surat", 21.2050, 72.8410),
                    new Station("MMCT", "Mumbai Central", 18.9700, 72.8190)),
            List.of(new Station("NDLS", "New Delhi", 28.6430, 77.2220),
                    new Station("CNB", "Kanpur", 26.4540, 80.3510),
                    new Station("PRYJ", "Prayagraj", 25.4460, 81.8290),
                    new Station("DDU", "Pt Deen Dayal Upadhyaya", 25.2820, 83.1190),
                    new Station("GAYA", "Gaya", 24.8030, 84.9990),
                    new Station("DHN", "Dhanbad", 23.7920, 86.4290),
                    new Station("HWH", "Howrah", 22.5830, 88.3420)),
            List.of(new Station("NDLS", "New Delhi", 28.6430, 77.2220),
                    new Station("AGC", "Agra", 27.1580, 77.9900),
                    new Station("VGLJ", "Jhansi", 25.4430, 78.5530),
                    new Station("BPL", "Bhopal", 23.2670, 77.4130),
                    new Station("NGP", "Nagpur", 21.1520, 79.0880),
                    new Station("BPQ", "Balharshah", 19.8500, 79.3500),
                    new Station("WL", "Warangal", 17.9729, 79.6060),
                    new Station("BZA", "Vijayawada", 16.5180, 80.6190),
                    new Station("MAS", "Chennai", 13.0820, 80.2750)),
            List.of(new Station("CSMT", "Mumbai CSMT", 18.9400, 72.8350),
                    new Station("PUNE", "Pune", 18.5290, 73.8740),
                    new Station("SUR", "Solapur", 17.6640, 75.8930),
                    new Station("GTL", "Guntakal", 15.1740, 77.3660),
                    new Station("SBC", "Bengaluru", 12.9780, 77.5690)),
            List.of(new Station("HWH", "Howrah", 22.5830, 88.3420),
                    new Station("KGP", "Kharagpur", 22.3400, 87.3250),
                    new Station("BBS", "Bhubaneswar", 20.2660, 85.8430),
                    new Station("VSKP", "Visakhapatnam", 17.7220, 83.2900),
                    new Station("RJY", "Rajahmundry", 16.9840, 81.7840),
                    new Station("BZA", "Vijayawada", 16.5180, 80.6190),
                    new Station("MAS", "Chennai", 13.0820, 80.2750)),
            List.of(new Station("MAS", "Chennai", 13.0820, 80.2750),
                    new Station("KPD", "Katpadi", 12.9720, 79.1380),
                    new Station("SA", "Salem", 11.6720, 78.1130),
                    new Station("CBE", "Coimbatore", 10.9970, 76.9670),
                    new Station("PGT", "Palakkad", 10.8010, 76.6390),
                    new Station("ERS", "Ernakulam", 9.9690, 76.2910),
                    new Station("TVC", "Thiruvananthapuram", 8.4870, 76.9520)),
            List.of(new Station("ADI", "Ahmedabad", 23.0260, 72.6010),
                    new Station("ABR", "Abu Road", 24.4810, 72.7830),
                    new Station("AII", "Ajmer", 26.4570, 74.6380),
                    new Station("JP", "Jaipur", 26.9200, 75.7870),
                    new Station("NDLS", "New Delhi", 28.6430, 77.2220)),
            List.of(new Station("NDLS", "New Delhi", 28.6430, 77.2220),
                    new Station("UMB", "Ambala", 30.3380, 76.8290),
                    new Station("LDH", "Ludhiana", 30.9120, 75.8480),
                    new Station("JUC", "Jalandhar", 31.3320, 75.5910),
                    new Station("ASR", "Amritsar", 31.6330, 74.8670)),
            List.of(new Station("HWH", "Howrah", 22.5830, 88.3420),
                    new Station("MLDT", "Malda", 25.0170, 88.1300),
                    new Station("NJP", "New Jalpaiguri", 26.6840, 88.4430),
                    new Station("NBQ", "New Bongaigaon", 26.4780, 90.5400),
                    new Station("GHY", "Guwahati", 26.1820, 91.7510)),
            List.of(new Station("LKO", "Lucknow", 26.8320, 80.9200),
                    new Station("GKP", "Gorakhpur", 26.7600, 83.3820),
                    new Station("CPR", "Chhapra", 25.7820, 84.7280),
                    new Station("PNBE", "Patna", 25.6030, 85.1370)),
            List.of(new Station("CSMT", "Mumbai CSMT", 18.9400, 72.8350),
                    new Station("NK", "Nashik", 19.9480, 73.8420),
                    new Station("BSL", "Bhusaval", 21.0470, 75.7880),
                    new Station("NGP", "Nagpur", 21.1520, 79.0880),
                    new Station("R", "Raipur", 21.2560, 81.6300),
                    new Station("TATA", "Tatanagar", 22.7690, 86.2000),
                    new Station("HWH", "Howrah", 22.5830, 88.3420)),
            List.of(new Station("SC", "Secunderabad", 17.4337, 78.5016),
                    new Station("MBNR", "Mahbubnagar", 16.7450, 77.9980),
                    new Station("KRNT", "Kurnool", 15.8330, 78.0420),
                    new Station("GTL", "Guntakal", 15.1740, 77.3660),
                    new Station("SBC", "Bengaluru", 12.9780, 77.5690)),
            List.of(new Station("NDLS", "New Delhi", 28.6430, 77.2220),
                    new Station("UMB", "Ambala", 30.3380, 76.8290),
                    new Station("LDH", "Ludhiana", 30.9120, 75.8480),
                    new Station("PTKC", "Pathankot", 32.2650, 75.6500),
                    new Station("JAT", "Jammu Tawi", 32.7060, 74.8800),
                    new Station("SVDK", "Katra", 32.9810, 74.9350)),
            List.of(new Station("NDLS", "New Delhi", 28.6430, 77.2220),
                    new Station("SRE", "Saharanpur", 29.9640, 77.5390),
                    new Station("HW", "Haridwar", 29.9460, 78.1530),
                    new Station("DDN", "Dehradun", 30.3140, 78.0330)),
            List.of(new Station("NDLS", "New Delhi", 28.6430, 77.2220),
                    new Station("MB", "Moradabad", 28.8300, 78.7680),
                    new Station("BE", "Bareilly", 28.3360, 79.4100),
                    new Station("LKO", "Lucknow", 26.8320, 80.9200),
                    new Station("BSB", "Varanasi", 25.3270, 82.9870)),
            List.of(new Station("JP", "Jaipur", 26.9200, 75.7870),
                    new Station("JU", "Jodhpur", 26.2840, 73.0230),
                    new Station("JSM", "Jaisalmer", 26.9200, 70.9250)),
            List.of(new Station("NDLS", "New Delhi", 28.6430, 77.2220),
                    new Station("RE", "Rewari", 28.1970, 76.6090),
                    new Station("BKN", "Bikaner", 28.0140, 73.3170)),
            List.of(new Station("ADI", "Ahmedabad", 23.0260, 72.6010),
                    new Station("SUNR", "Surendranagar", 22.7330, 71.6440),
                    new Station("RJT", "Rajkot", 22.3130, 70.8020),
                    new Station("JAM", "Jamnagar", 22.4660, 70.0660),
                    new Station("DWK", "Dwarka", 22.2470, 68.9700)),
            List.of(new Station("ADI", "Ahmedabad", 23.0260, 72.6010),
                    new Station("GIMB", "Gandhidham", 23.0670, 70.1330),
                    new Station("BHUJ", "Bhuj", 23.2590, 69.6700)),
            List.of(new Station("PNVL", "Panvel", 18.9890, 73.1210),
                    new Station("RN", "Ratnagiri", 16.9850, 73.3370),
                    new Station("MAO", "Madgaon", 15.2680, 73.9710),
                    new Station("UD", "Udupi", 13.3380, 74.7590),
                    new Station("MAQ", "Mangaluru", 12.8640, 74.8430),
                    new Station("CLT", "Kozhikode", 11.2470, 75.7810),
                    new Station("ERS", "Ernakulam", 9.9690, 76.2910)),
            List.of(new Station("MAS", "Chennai", 13.0820, 80.2750),
                    new Station("VM", "Villupuram", 11.9420, 79.4990),
                    new Station("TPJ", "Tiruchchirappalli", 10.7950, 78.6860),
                    new Station("MDU", "Madurai", 9.9200, 78.1100),
                    new Station("TEN", "Tirunelveli", 8.7300, 77.7100),
                    new Station("CAPE", "Kanniyakumari", 8.0870, 77.5490)),
            List.of(new Station("MDU", "Madurai", 9.9200, 78.1100),
                    new Station("RMM", "Rameswaram", 9.2820, 79.3050)),
            List.of(new Station("PUNE", "Pune", 18.5290, 73.8740),
                    new Station("MRJ", "Miraj", 16.8220, 74.6410),
                    new Station("BGM", "Belagavi", 15.8490, 74.5050),
                    new Station("UBL", "Hubballi", 15.3500, 75.1490),
                    new Station("DVG", "Davangere", 14.4660, 75.9200),
                    new Station("ASK", "Arsikere", 13.3130, 76.2570),
                    new Station("SBC", "Bengaluru", 12.9780, 77.5690)),
            List.of(new Station("INDB", "Indore", 22.7180, 75.8680),
                    new Station("UJN", "Ujjain", 23.1820, 75.7820),
                    new Station("BPL", "Bhopal", 23.2670, 77.4130),
                    new Station("NDLS", "New Delhi", 28.6430, 77.2220)),
            List.of(new Station("BPL", "Bhopal", 23.2670, 77.4130),
                    new Station("ET", "Itarsi", 22.6070, 77.7680),
                    new Station("JBP", "Jabalpur", 23.1650, 79.9510),
                    new Station("KTE", "Katni", 23.8330, 80.3950),
                    new Station("STA", "Satna", 24.5720, 80.8310),
                    new Station("PRYJ", "Prayagraj", 25.4460, 81.8290),
                    new Station("DDU", "Pt Deen Dayal Upadhyaya", 25.2820, 83.1190),
                    new Station("PNBE", "Patna", 25.6030, 85.1370)),
            List.of(new Station("NGP", "Nagpur", 21.1520, 79.0880),
                    new Station("R", "Raipur", 21.2560, 81.6300),
                    new Station("BSP", "Bilaspur", 22.0950, 82.1680),
                    new Station("ROU", "Rourkela", 22.2270, 84.8620),
                    new Station("RNC", "Ranchi", 23.3500, 85.3350),
                    new Station("BKSC", "Bokaro", 23.6570, 86.0840),
                    new Station("DHN", "Dhanbad", 23.7920, 86.4290)),
            List.of(new Station("R", "Raipur", 21.2560, 81.6300),
                    new Station("TIG", "Titlagarh", 20.2900, 83.1500),
                    new Station("VZM", "Vizianagaram", 18.1130, 83.3950),
                    new Station("VSKP", "Visakhapatnam", 17.7220, 83.2900)),
            List.of(new Station("BBS", "Bhubaneswar", 20.2660, 85.8430),
                    new Station("SBP", "Sambalpur", 21.4700, 83.9700),
                    new Station("BSP", "Bilaspur", 22.0950, 82.1680),
                    new Station("KTE", "Katni", 23.8330, 80.3950),
                    new Station("JBP", "Jabalpur", 23.1650, 79.9510)),
            List.of(new Station("GHY", "Guwahati", 26.1820, 91.7510),
                    new Station("LMG", "Lumding", 25.7510, 93.1700),
                    new Station("DMV", "Dimapur", 25.9060, 93.7270),
                    new Station("MXN", "Mariani", 26.6570, 94.3180),
                    new Station("DBRG", "Dibrugarh", 27.4700, 94.9300)),
            List.of(new Station("GHY", "Guwahati", 26.1820, 91.7510),
                    new Station("LMG", "Lumding", 25.7510, 93.1700),
                    new Station("SCL", "Silchar", 24.8270, 92.7950),
                    new Station("AGTL", "Agartala", 23.7930, 91.2760)),
            List.of(new Station("HWH", "Howrah", 22.5830, 88.3420),
                    new Station("KIUL", "Kiul", 25.1760, 86.0940),
                    new Station("BGP", "Bhagalpur", 25.2400, 86.9730)),
            List.of(new Station("PNBE", "Patna", 25.6030, 85.1370),
                    new Station("SPJ", "Samastipur", 25.8610, 85.7810),
                    new Station("DBG", "Darbhanga", 26.1530, 85.9050)),
            List.of(new Station("SC", "Secunderabad", 17.4337, 78.5016),
                    new Station("NZB", "Nizamabad", 18.6700, 78.1000),
                    new Station("NED", "Nanded", 19.1520, 77.3000),
                    new Station("AWB", "Chhatrapati Sambhajinagar", 19.8600, 75.3100),
                    new Station("MMR", "Manmad", 20.2510, 74.4390),
                    new Station("CSMT", "Mumbai CSMT", 18.9400, 72.8350)),
            List.of(new Station("SC", "Secunderabad", 17.4337, 78.5016),
                    new Station("GTL", "Guntakal", 15.1740, 77.3660),
                    new Station("HX", "Kadapa", 14.4660, 78.8240),
                    new Station("RU", "Renigunta", 13.6500, 79.5130),
                    new Station("TPTY", "Tirupati", 13.6280, 79.4190),
                    new Station("MAS", "Chennai", 13.0820, 80.2750)),
            List.of(new Station("SBC", "Bengaluru", 12.9780, 77.5690),
                    new Station("SA", "Salem", 11.6720, 78.1130),
                    new Station("CBE", "Coimbatore", 10.9970, 76.9670),
                    new Station("ERS", "Ernakulam", 9.9690, 76.2910)),
            List.of(new Station("ADI", "Ahmedabad", 23.0260, 72.6010),
                    new Station("RTM", "Ratlam", 23.3400, 75.0500),
                    new Station("BPL", "Bhopal", 23.2670, 77.4130),
                    new Station("NGP", "Nagpur", 21.1520, 79.0880)));

    /** Short city routes. */
    private static final List<List<Station>> SUBURBAN_LINES = List.of(
            List.of(new Station("LPI", "Lingampalli", 17.4830, 78.3170),
                    new Station("HTCY", "Hitech City", 17.4700, 78.3850),
                    new Station("BMT", "Begumpet", 17.4390, 78.4600),
                    new Station("SC", "Secunderabad", 17.4337, 78.5016)),
            List.of(new Station("CCG", "Churchgate", 18.9350, 72.8270),
                    new Station("DR", "Dadar", 19.0180, 72.8430),
                    new Station("ADH", "Andheri", 19.1190, 72.8470),
                    new Station("BVI", "Borivali", 19.2290, 72.8570)),
            List.of(new Station("MSB", "Chennai Beach", 13.0920, 80.2920),
                    new Station("MS", "Chennai Egmore", 13.0790, 80.2610),
                    new Station("GDY", "Guindy", 13.0090, 80.2130),
                    new Station("TBM", "Tambaram", 12.9250, 80.1170)),
            List.of(new Station("SDAH", "Sealdah", 22.5670, 88.3710),
                    new Station("DDJ", "Dum Dum", 22.6210, 88.3930),
                    new Station("BP", "Barrackpore", 22.7600, 88.3690),
                    new Station("NH", "Naihati", 22.8920, 88.4180)));

    private record Demo(TrainType type, String name, double cruiseKmph) {
    }

    private static final List<Demo> DEMOS = List.of(
            new Demo(TrainType.VANDE_BHARAT, "Vande Bharat", 105),
            new Demo(TrainType.VANDE_BHARAT_SLEEPER, "Vande Bharat Sleeper", 100),
            new Demo(TrainType.AMRIT_BHARAT, "Amrit Bharat", 80),
            new Demo(TrainType.NAMO_BHARAT, "Namo Bharat", 85),
            new Demo(TrainType.GATIMAAN, "Gatimaan Express", 105),
            new Demo(TrainType.RAJDHANI, "Rajdhani Express", 95),
            new Demo(TrainType.TEJAS, "Tejas Express", 95),
            new Demo(TrainType.SHATABDI, "Shatabdi Express", 92),
            new Demo(TrainType.JAN_SHATABDI, "Jan Shatabdi Express", 80),
            new Demo(TrainType.DURONTO, "Duronto Express", 90),
            new Demo(TrainType.HUMSAFAR, "Humsafar Express", 82),
            new Demo(TrainType.GARIB_RATH, "Garib Rath Express", 80),
            new Demo(TrainType.SAMPARK_KRANTI, "Sampark Kranti Express", 78),
            new Demo(TrainType.ANTYODAYA, "Antyodaya Express", 75),
            new Demo(TrainType.UDAY, "Uday Express", 78),
            new Demo(TrainType.DOUBLE_DECKER, "Double Decker Express", 78),
            new Demo(TrainType.MAHAMANA, "Mahamana Express", 75),
            new Demo(TrainType.INTERCITY, "Intercity Express", 70),
            new Demo(TrainType.SUPERFAST, "Superfast Express", 78),
            new Demo(TrainType.EXPRESS, "Mail Express", 65),
            new Demo(TrainType.SPECIAL, "Holiday Special", 60),
            new Demo(TrainType.PASSENGER, "Passenger", 45),
            new Demo(TrainType.MEMU, "MEMU", 50),
            new Demo(TrainType.DEMU, "DEMU", 45),
            new Demo(TrainType.SUBURBAN, "Suburban Local", 45),
            new Demo(TrainType.TOURIST, "Tourist Train", 60),
            new Demo(TrainType.HERITAGE, "Heritage Steam", 30));

    private static final Set<TrainType> EVERYDAY = EnumSet.of(TrainType.VANDE_BHARAT,
            TrainType.VANDE_BHARAT_SLEEPER, TrainType.AMRIT_BHARAT, TrainType.RAJDHANI, TrainType.SHATABDI,
            TrainType.DURONTO, TrainType.HUMSAFAR, TrainType.SUPERFAST, TrainType.EXPRESS, TrainType.INTERCITY,
            TrainType.SPECIAL, TrainType.PASSENGER, TrainType.MEMU, TrainType.DEMU);
    private static final int PAIRS_PER_LINE = 7;

    /** Odd, so that the usual numbering of pairs holds. */
    static final int FIRST_PAIR = 101;

    private DemoTrains() {
    }

    /**
     * The first trains cover every type once. The rest fill the map with everyday ones, in pairs that run the
     * same line in opposite directions, numbered from {@link #FIRST_PAIR}.
     */
    static List<Train> create() {
        List<Train> trains = new ArrayList<>();
        for (int i = 0; i < DEMOS.size(); i++) {
            Demo demo = DEMOS.get(i);
            List<List<Station>> lines = demo.type == TrainType.SUBURBAN ? SUBURBAN_LINES : MAIN_LINES;
            List<Station> line = lines.get(i % lines.size());
            trains.add(build(i + 1, demo, i % 2 == 1 ? line.reversed() : line));
        }
        List<Demo> everyday = DEMOS.stream()
                .filter(demo -> EVERYDAY.contains(demo.type))
                .toList();
        for (int i = 0; i < MAIN_LINES.size() * PAIRS_PER_LINE; i++) {
            addPair(trains, everyday.get(i % everyday.size()), MAIN_LINES.get(i % MAIN_LINES.size()));
        }
        Demo local = DEMOS.stream().filter(demo -> demo.type == TrainType.SUBURBAN).findFirst().orElseThrow();
        for (int i = 0; i < SUBURBAN_LINES.size() * PAIRS_PER_LINE; i++) {
            addPair(trains, local, SUBURBAN_LINES.get(i % SUBURBAN_LINES.size()));
        }
        return trains;
    }

    private static void addPair(List<Train> trains, Demo demo, List<Station> line) {
        int number = FIRST_PAIR + trains.size() - DEMOS.size();
        trains.add(build(number, demo, line));
        trains.add(build(number + 1, demo, line.reversed()));
    }

    private static Train build(int value, Demo demo, List<Station> stations) {
        String number = "%05d".formatted(value);
        String name = "Demo " + stations.getLast().name + " " + demo.name;
        List<GeoPoint> path = new ArrayList<>();
        List<Stop> stops = new ArrayList<>();
        path.add(stations.getFirst().point());
        double km = 0;
        Duration clock = Duration.ZERO;

        for (int i = 0; i < stations.size(); i++) {
            Station station = stations.get(i);
            if (i > 0) {
                double before = km;
                for (GeoPoint point : curve(stations, i - 1)) {
                    km += path.getLast().distanceKmTo(point);
                    path.add(point);
                }
                clock = clock.plusMinutes(Math.round((km - before) / demo.cruiseKmph * 60));
            }
            boolean terminus = i == 0 || i == stations.size() - 1;
            Duration departure = terminus ? clock : clock.plus(HALT);
            stops.add(new Stop(station.code(), station.name(), station.point(), km, clock, departure,
                    demoPlatform(number, station)));
            clock = departure;
        }
        return new Train(number, name, demo.type, stops, path);
    }

    private static String demoPlatform(String number, Station station) {
        return String.valueOf(1 + Math.floorMod((number + station.code).hashCode(), 6));
    }

    /** Catmull-Rom curve from station {@code i} to {@code i + 1}, excluding the first point. */
    private static List<GeoPoint> curve(List<Station> stations, int i) {
        Station a = stations.get(Math.max(0, i - 1));
        Station b = stations.get(i);
        Station c = stations.get(i + 1);
        Station d = stations.get(Math.min(stations.size() - 1, i + 2));
        List<GeoPoint> points = new ArrayList<>();
        for (int step = 1; step <= CURVE_STEPS; step++) {
            double t = (double) step / CURVE_STEPS;
            points.add(new GeoPoint(
                    spline(a.lat, b.lat, c.lat, d.lat, t),
                    spline(a.lng, b.lng, c.lng, d.lng, t)));
        }
        return Collections.unmodifiableList(points);
    }

    private static double spline(double a, double b, double c, double d, double t) {
        double tension = 0.35;
        double m1 = tension * (c - a);
        double m2 = tension * (d - b);
        double t2 = t * t;
        double t3 = t2 * t;
        return (2 * t3 - 3 * t2 + 1) * b + (t3 - 2 * t2 + t) * m1 + (3 * t2 - 2 * t3) * c + (t3 - t2) * m2;
    }
}

package com.localpulse.voice;

import java.text.Normalizer;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.IntStream;

import com.localpulse.common.ReportType;
import com.localpulse.network.Station;

/**
 * Turns a Hindi, Marathi or English sentence into a draft report by looking for known words. The three are often mixed
 * in one sentence, so all words are tried every time. A word list is enough here because there are few things to report,
 * it can be read and tested, and the person checks the draft before it is sent.
 */
final class SentenceReader {

    // Beginnings of words, because Hindi and Marathi add endings: उशीर, उशिरा, उशिराने. One that starts with "=" must be
    // the whole word: "=band" (closed) is not Bandra.
    private static final List<String> WATER = List.of("पानी", "पाणी", "पाण्", "जलभराव", "तुंब", "paani", "pani", "water", "flood");
    private static final List<String> BLOCK = List.of("मेगा", "मेगाब्ल", "mega");
    private static final List<String> CANCELLED = List.of("रद्द", "कैंस", "कॅन्स", "cancel", "radd");
    private static final List<String> LATE = List.of("लेट", "देर", "उशी", "उशि", "विलंब", "=late", "delay", "=der", "ushir");
    private static final List<String> PLATFORM = List.of("प्लेटफ", "प्लॅटफ", "फलाट", "platform");
    private static final List<String> CHANGED = List.of("बदल", "चेंज", "change", "badal");
    private static final List<String> CAME = List.of("आई", "आय", "आली", "आला", "आले", "=आ", "come", "came", "arrive", "aayi", "aaya", "aai", "aali");
    private static final List<String> NOT = List.of("नहीं", "नही", "नाही", "नाहि", "मत", "not", "no", "never", "didn", "isn", "hasn", "nahi", "nahin");
    private static final List<String> STUCK = List.of("बंद", "ठप", "रुक", "थांब", "अटक", "cannot", "stopped", "stuck", "closed", "=band");
    private static final List<String> BESIDE = List.of("बाजू", "किनार", "शेजार", "beside");
    private static final List<String> TRACK = List.of("पटर", "ट्रैक", "ट्रॅक", "रूळ", "रुळ", "track", "patri");

    private static final List<String> MINUTE = List.of("मिनट", "मिनिट", "minute", "=min", "=mins", "minat");
    private static final List<String> HOUR = List.of("घंट", "तास", "hour", "ghant");
    private static final List<String> HALF = List.of("आध", "अर्ध", "half", "aadh");
    private static final List<String> ONE_AND_A_HALF = List.of("डेढ", "दीड", "dedh");

    private static final List<String> AT = List.of("में", "पर", "स्टेशन", "स्टेशनवर", "स्टेशनला", "स्थानक", "स्थानकात", "येथे", "इथे", "station", "mein", "par");
    private static final List<String> AT_ENDINGS = List.of("ला", "त", "मध्ये", "वर", "जवळ");
    private static final List<String> TOWARDS = List.of("जान", "जाण", "जात", "वाली", "going");
    private static final List<String> BEFORE_PLACE = List.of("at", "in", "near");

    private static final Map<String, Integer> NUMBERS = numbers();

    private final List<Station> stations;

    SentenceReader(List<Station> stations) {
        this.stations = stations;
    }

    SpokenReport read(String sentence) {
        String[] words = words(sentence);
        ReportType type = null;
        int at;
        // The cause comes before its effect: "because of the water the train is late" is about the water.
        if ((at = first(words, WATER)) >= 0) {
            type = ReportType.WATERLOGGING;
        } else if ((at = first(words, BLOCK)) >= 0) {
            type = ReportType.MEGA_BLOCK;
        } else if ((at = first(words, CANCELLED)) >= 0) {
            type = ReportType.CANCELLED;
        } else if (first(words, PLATFORM) >= 0 && (at = first(words, CHANGED)) >= 0) {
            type = ReportType.PLATFORM_CHANGE;
        } else if ((at = first(words, LATE)) >= 0) {
            type = ReportType.DELAY;
        } else if ((at = first(words, CAME)) >= 0 && negated(words, at)) {
            return new SpokenReport(ReportType.TRAIN_NOT_ARRIVED, null, null, null, station(words), false);
        } else if (first(words, PLATFORM) >= 0) {
            type = ReportType.PLATFORM_ISSUE;
            at = -1;
        }
        if (type != null && at >= 0 && negated(words, at)) {
            return new SpokenReport(null, null, null, null, station(words), true);
        }
        boolean aboutPlatform = type == ReportType.PLATFORM_CHANGE || type == ReportType.PLATFORM_ISSUE;
        return new SpokenReport(type,
                type == ReportType.DELAY ? minutes(words) : null,
                aboutPlatform ? platform(words) : null,
                type == ReportType.WATERLOGGING ? waterLevel(words) : null,
                station(words), false);
    }

    /** "late नहीं है" puts the no after the word, "not late" before it. */
    private static boolean negated(String[] words, int at) {
        return IntStream.rangeClosed(at - 2, at + 2).filter(i -> i >= 0 && i < words.length && i != at)
                .anyMatch(i -> NOT.contains(words[i])
                        // "platform no 4" and "no water" use the same word
                        && !(words[i].equals("no") && i > 0 && starts(words[i - 1], PLATFORM)));
    }

    private static Integer minutes(String[] words) {
        for (int i = 0; i < words.length; i++) {
            Integer number = i > 0 ? NUMBERS.getOrDefault(words[i - 1], digits(words[i - 1])) : null;
            Integer minutes = null;
            if (starts(words[i], MINUTE)) {
                minutes = number;
            } else if (starts(words[i], HOUR) && i > 0) {
                minutes = starts(words[i - 1], HALF) || i > 1 && starts(words[i - 2], HALF) ? Integer.valueOf(30)
                        : starts(words[i - 1], ONE_AND_A_HALF) ? Integer.valueOf(90)
                        : number == null ? null : Integer.valueOf(number * 60);
            }
            if (minutes != null && minutes >= 1 && minutes <= 240) {
                return minutes;
            }
        }
        return null;
    }

    /** The number after the word, or just before it. "Platform 3 changed to 5" is about the last one. */
    private static Integer platform(String[] words) {
        int at = first(words, PLATFORM);
        boolean changed = first(words, CHANGED) >= 0;
        Integer found = null;
        for (int i = at + 1; i < words.length; i++) {
            Integer number = platformNumber(words[i]);
            if (number != null) {
                found = number;
                if (!changed) {
                    return found;
                }
            }
        }
        for (int i = at - 1; found == null && i >= Math.max(0, at - 2); i--) {
            found = platformNumber(words[i]);
        }
        return found;
    }

    private static Integer platformNumber(String word) {
        Integer number = NUMBERS.getOrDefault(word, digits(word));
        return number != null && number >= 1 && number <= 20 ? number : null;
    }

    private static Integer waterLevel(String[] words) {
        if (first(words, STUCK) >= 0) {
            return 3;
        }
        if (first(words, BESIDE) >= 0) {
            return 1;
        }
        return first(words, TRACK) >= 0 ? 2 : null;
    }

    /**
     * Only a station that the sentence places the person at. In "the Kalyan train is late", Kalyan is where the train
     * goes, and the report belongs to the station the person has open.
     */
    private String station(String[] words) {
        String found = null;
        int longest = 0;
        for (Station station : stations) {
            for (String name : names(station)) {
                String[] parts = words(name);
                for (int i = 0; i + parts.length <= words.length; i++) {
                    if (parts.length >= longest && placedAt(words, i, parts)) {
                        if (parts.length > longest || found == null) {
                            found = station.id();
                            longest = parts.length;
                        }
                    }
                }
            }
        }
        return found;
    }

    private static boolean placedAt(String[] words, int from, String[] name) {
        int last = from + name.length - 1;
        if (!Arrays.equals(words, from, last, name, 0, name.length - 1)) {
            return false;
        }
        String next = last + 1 < words.length ? words[last + 1] : "";
        if (starts(next, TOWARDS)) {
            return false;
        }
        String end = name[name.length - 1];
        if (words[last].equals(end)) {
            return AT.contains(next) || from > 0 && BEFORE_PLACE.contains(words[from - 1]);
        }
        // Marathi joins the ending to the name, and कुर्ला becomes कुर्ल्या before it.
        String stem = end.endsWith("ा") ? end.substring(0, end.length() - 1) + "्या" : end;
        return words[last].startsWith(stem) && AT_ENDINGS.contains(words[last].substring(stem.length()))
                || words[last].startsWith(end) && AT_ENDINGS.contains(words[last].substring(end.length()));
    }

    private static List<String> names(Station station) {
        String english = station.name().replace(" Junction", "");
        return switch (station.id()) {
            // The names people say, where they differ from the board.
            case "sion" -> List.of(english, station.nameMr(), "सायन");
            case "csmt" -> List.of(english, station.nameMr(), "सीएसएमटी", "सीएसटी", "CST", "VT");
            case "bandra" -> List.of(english, station.nameMr(), "बांद्रा");
            case "thane" -> List.of(english, station.nameMr(), "थाने");
            case "sewri" -> List.of(english, station.nameMr(), "सेवरी");
            default -> station.nameHi() == null ? List.of(english, station.nameMr())
                    : List.of(english, station.nameMr(), station.nameHi());
        };
    }

    private static int first(String[] words, List<String> beginnings) {
        return IntStream.range(0, words.length).filter(i -> starts(words[i], beginnings)).findFirst().orElse(-1);
    }

    private static boolean starts(String word, List<String> beginnings) {
        return beginnings.stream().anyMatch(start ->
                start.startsWith("=") ? word.equals(start.substring(1)) : word.startsWith(start));
    }

    private static Integer digits(String word) {
        return word.matches("[0-9]{1,3}") ? Integer.valueOf(word) : null;
    }

    /** Lower case, plain digits, and one spelling for marks that keyboards and speech engines write differently. */
    private static String[] words(String sentence) {
        StringBuilder text = new StringBuilder();
        Normalizer.normalize(sentence, Normalizer.Form.NFD).toLowerCase(Locale.ROOT).codePoints()
                .filter(c -> c != 0x093C && c != 0x200C && c != 0x200D)
                .map(c -> c == 0x0901 ? 0x0902 : c)
                .forEach(c -> {
                    if (Character.getType(c) == Character.DECIMAL_DIGIT_NUMBER) {
                        text.append(Character.getNumericValue(c));
                    } else {
                        text.appendCodePoint(c);
                    }
                });
        return Arrays.stream(text.toString().split("[^\\p{L}\\p{M}\\p{N}]+")).filter(word -> !word.isEmpty())
                .toArray(String[]::new);
    }

    private static Map<String, Integer> numbers() {
        Map<String, Integer> numbers = new HashMap<>();
        add(numbers, 1, "एक ek one");
        add(numbers, 2, "दो दोन do two");
        add(numbers, 3, "तीन teen three");
        add(numbers, 4, "चार chaar char four");
        add(numbers, 5, "पांच पाच paanch panch pach five");
        add(numbers, 6, "छह छः छे सहा six");
        add(numbers, 7, "सात saat seven");
        add(numbers, 8, "आठ aath eight");
        add(numbers, 9, "नौ नऊ nau nine");
        add(numbers, 10, "दस दहा das daha ten");
        add(numbers, 12, "बारह बारा twelve");
        add(numbers, 15, "पंद्रह पन्द्रह पंधरा pandrah fifteen");
        add(numbers, 20, "बीस वीस bees twenty");
        add(numbers, 25, "पच्चीस पंचवीस twentyfive");
        add(numbers, 30, "तीस tees thirty");
        add(numbers, 35, "पैंतीस पस्तीस");
        add(numbers, 40, "चालीस चाळीस forty");
        add(numbers, 45, "पैंतालीस पंचेचाळीस fortyfive");
        add(numbers, 50, "पचास पन्नास fifty");
        add(numbers, 60, "साठ sixty");
        return numbers;
    }

    private static void add(Map<String, Integer> numbers, int value, String names) {
        for (String name : words(names)) {
            numbers.put(name, value);
        }
    }
}

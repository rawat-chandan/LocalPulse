package com.localpulse.voice;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import com.localpulse.network.Station;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class SentenceReaderTest {

    private final SentenceReader reader = new SentenceReader(List.of(
            station("dadar", "Dadar", "दादर"), station("kurla", "Kurla", "कुर्ला"), station("sion", "Sion", "शीव"),
            station("kalyan", "Kalyan Junction", "कल्याण"), station("matunga", "Matunga", "माटुंगा"),
            station("matunga-road", "Matunga Road", "माटुंगा रोड"), station("thane", "Thane", "ठाणे")));

    @ParameterizedTest
    @CsvSource(nullValues = "-", value = {
            // Hindi
            "ट्रेन दस मिनट लेट है, DELAY, 10",
            "ट्रेन 10 मिनट लेट है, DELAY, 10",
            "९:३० की ट्रेन १५ मिनट देर से चल रही है, DELAY, 15",
            "गाड़ी आधा घंटा लेट है, DELAY, 30",
            "डेढ़ घंटे की देरी है, DELAY, 90",
            "ट्रेन बहुत लेट है, DELAY, -",
            "ट्रेन नहीं आई, TRAIN_NOT_ARRIVED, -",
            "ट्रेन अभी तक नहीं आयी है, TRAIN_NOT_ARRIVED, -",
            "ट्रेन रद्द हो गई, CANCELLED, -",
            "आज मेगा ब्लॉक है, MEGA_BLOCK, -",
            "पानी की वजह से ट्रेन लेट है, WATERLOGGING, -",
            // Marathi
            "ट्रेन दहा मिनिटे उशिरा आहे, DELAY, 10",
            "गाडी वीस मिनिटं उशीराने धावत आहे, DELAY, 20",
            "अर्धा तास उशीर झाला, DELAY, 30",
            "गाडी आली नाही, TRAIN_NOT_ARRIVED, -",
            "ट्रेन अजून आलेली नाही, TRAIN_NOT_ARRIVED, -",
            "लोकल रद्द झाली, CANCELLED, -",
            "रुळावर पाणी आहे, WATERLOGGING, -",
            // English, and Hindi in Latin letters
            "train is 10 minutes late, DELAY, 10",
            "the train is delayed by twenty minutes, DELAY, 20",
            "the train never came, TRAIN_NOT_ARRIVED, -",
            "train das minute late hai, DELAY, 10",
            "train nahi aayi, TRAIN_NOT_ARRIVED, -",
            "train late at Bandra, DELAY, -",
            "good morning everyone, -, -",
            "आज मौसम अच्छा है, -, -",
    })
    void understandsWhatHappened(String text, String type, Integer minutes) {
        SpokenReport draft = reader.read(text);
        assertThat(draft.type() == null ? null : draft.type().name()).isEqualTo(type);
        assertThat(draft.delayMinutes()).isEqualTo(minutes);
        assertThat(draft.denied()).isFalse();
    }

    @ParameterizedTest
    @CsvSource({
            "प्लेटफॉर्म नंबर 4 पर दिक्कत है, PLATFORM_ISSUE, 4",
            "प्लेटफॉर्म तीन से बदलकर पांच हो गया, PLATFORM_CHANGE, 5",
            "फलाट क्रमांक दोन बदलला, PLATFORM_CHANGE, 2",
            "platform no 6 is broken, PLATFORM_ISSUE, 6",
            "platform changed to 3, PLATFORM_CHANGE, 3",
    })
    void understandsPlatforms(String text, String type, int platform) {
        SpokenReport draft = reader.read(text);
        assertThat(draft.type().name()).isEqualTo(type);
        assertThat(draft.platform()).isEqualTo(platform);
    }

    @ParameterizedTest
    @CsvSource({
            "पटरी पर पानी है, 2", "रुळांवर पाणी आले आहे, 2", "पानी भर गया है ट्रेनें बंद हैं, 3",
            "रुळाच्या बाजूला पाणी आहे, 1", "water on the tracks at Bandra, 2",
    })
    void understandsHowHighTheWaterIs(String text, int level) {
        assertThat(reader.read(text).waterLevel()).isEqualTo(level);
    }

    @ParameterizedTest
    @CsvSource({"ट्रेन लेट नहीं है", "ट्रेन उशिरा नाही", "the train is not late", "पटरी पर पानी नहीं है", "no water here"})
    void aDeniedProblemIsNotAReport(String text) {
        SpokenReport draft = reader.read(text);
        assertThat(draft.denied()).isTrue();
        assertThat(draft.type()).isNull();
    }

    @ParameterizedTest
    @CsvSource(nullValues = "-", value = {
            "सायन में पानी भर गया है, sion", "दादर स्टेशन पर ट्रेन लेट है, dadar", "दादरला ट्रेन उशिरा आहे, dadar",
            "कुर्ल्यात पाणी आहे, kurla", "कुर्ला में पानी है, kurla", "train is late at Matunga Road, matunga-road",
            "माटुंगा रोड पर ट्रेन लेट है, matunga-road", "थाने में ट्रेन लेट है, thane",
            // where the train goes is not where the person is
            "कल्याण ट्रेन लेट है, -", "कल्याणला जाणारी ट्रेन उशिरा आहे, -", "the Kalyan train is late, -",
    })
    void findsTheStationOnlyWhenThePersonIsThere(String text, String station) {
        assertThat(reader.read(text).stationId()).isEqualTo(station);
    }

    @Test
    void impossibleNumbersAreLeftOut() {
        assertThat(reader.read("train is 900 minutes late").delayMinutes()).isNull();
        assertThat(reader.read("platform 45 is broken").platform()).isNull();
    }

    private static Station station(String id, String name, String nameMr) {
        return new Station(id, name, nameMr, null, 0, 0);
    }
}

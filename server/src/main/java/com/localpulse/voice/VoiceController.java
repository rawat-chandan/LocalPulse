package com.localpulse.voice;

import com.localpulse.network.NetworkService;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@RestController
class VoiceController {

    record Sentence(@NotBlank @Size(max = 280) String text) {
    }

    private final SentenceReader reader;

    VoiceController(NetworkService network) {
        this.reader = new SentenceReader(network.stations());
    }

    /** Only reads the sentence. Nothing is stored or reported until the person sends the form. */
    @PostMapping("/api/reports/draft")
    SpokenReport draft(@Valid @RequestBody Sentence sentence) {
        return reader.read(sentence.text());
    }
}

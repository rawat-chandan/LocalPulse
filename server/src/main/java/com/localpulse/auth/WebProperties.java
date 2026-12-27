package com.localpulse.auth;

import java.util.List;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** @param origins other sites that may call the API from a browser, such as a frontend on GitHub Pages. Empty is safest */
@ConfigurationProperties("localpulse.web")
record WebProperties(List<String> origins) {
}

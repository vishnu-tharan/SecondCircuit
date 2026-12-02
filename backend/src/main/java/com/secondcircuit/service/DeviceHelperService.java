package com.secondcircuit.service;

import com.secondcircuit.dto.AiDtos;
import com.secondcircuit.model.CollectionRequest.Condition;
import com.secondcircuit.model.DeviceCategory;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

@Service
public class DeviceHelperService {

    private static final Logger log = LoggerFactory.getLogger(DeviceHelperService.class);
    private static final String DEFAULT_MODEL = "gemini-flash-lite-latest";
    private static final String BACKUP_MODEL = "gemini-flash-latest";
    private static final String GEMINI_URL = "https://generativelanguage.googleapis.com/v1beta/models/%s:generateContent";
    private static final Duration TIMEOUT = Duration.ofSeconds(25);
    private static final BigDecimal MIN_WEIGHT = new BigDecimal("0.001");
    private static final BigDecimal MAX_WEIGHT = new BigDecimal("99999.999");
    private static final Pattern NUMBER_PATTERN = Pattern.compile("\\b([1-9][0-9]{0,2})\\b");
    private static final Map<String, Integer> WORD_QUANTITIES = Map.of(
            "two", 2, "three", 3, "four", 4, "five", 5,
            "six", 6, "seven", 7, "eight", 8, "nine", 9, "ten", 10);
    private static final List<String> KNOWN_BRANDS = List.of(
            "Apple", "Samsung", "Dell", "HP", "Lenovo", "Asus", "Acer", "Huawei",
            "Xiaomi", "Redmi", "Nokia", "Sony", "LG", "Canon", "Epson", "Brother",
            "Logitech", "TP-Link", "D-Link", "Cisco", "OnePlus", "Oppo", "Vivo", "Realme");

    private final JsonMapper json;
    private final HttpClient httpClient;
    private final String apiKey;
    private final String model;

    @Autowired
    public DeviceHelperService(JsonMapper json,
            @Value("${GEMINI_API_KEY:}") String apiKey,
            @Value("${GEMINI_MODEL:" + DEFAULT_MODEL + "}") String model) {
        this(json, HttpClient.newBuilder().connectTimeout(TIMEOUT).build(), apiKey, model);
    }

    DeviceHelperService(JsonMapper json, HttpClient httpClient, String apiKey, String model) {
        this.json = json;
        this.httpClient = httpClient;
        this.apiKey = apiKey == null ? "" : apiKey.strip();
        this.model = (model == null || model.isBlank()) ? DEFAULT_MODEL : model.strip();
    }

    public AiDtos.DeviceSuggestion suggest(String description) {
        if (!apiKey.isBlank()) {
            try {
                AiDtos.DeviceSuggestion aiSuggestion = suggestWithGemini(description);
                if (aiSuggestion != null) {
                    return aiSuggestion;
                }
            } catch (Exception exception) {
                log.warn("Gemini device helper failed ({}), using built-in fallback.", exception.getClass().getSimpleName());
            }
        }
        return suggestWithFallback(description);
    }

    private AiDtos.DeviceSuggestion suggestWithGemini(String description) throws Exception {
        String categories = Arrays.stream(DeviceCategory.values()).map(Enum::name).collect(Collectors.joining(", "));
        String conditions = Arrays.stream(Condition.values()).map(Enum::name).collect(Collectors.joining(", "));
        String prompt = """
                You help people in Sri Lanka fill out an electronics recycling and reuse handover form.
                Analyze the user's device description and return ONLY a JSON object with these exact keys:
                - "name": concise device name (max 100 characters)
                - "category": MUST be one of [%s]
                - "brand": brand name or null if unknown (max 80 characters)
                - "model": model name or null if unknown (max 80 characters)
                - "condition": MUST be one of [%s]
                - "quantity": integer between 1 and 1000
                - "estimatedWeightKg": realistic total weight in kg for the quantity (number between 0.001 and 99999.999)
                - "safetyNotes": short safety warning if there is a battery, swollen/leaking battery, cracked glass, or electrical hazard, otherwise null (max 300 characters)
                - "tip": one short practical sentence advising repair, reuse, data wiping, or responsible recycling (max 240 characters)

                User description: %s
                """.formatted(categories, conditions, description);

        Map<String, Object> generationConfig = new LinkedHashMap<>();
        generationConfig.put("temperature", 0.2);
        generationConfig.put("maxOutputTokens", 1024);
        generationConfig.put("responseMimeType", "application/json");
        generationConfig.put("thinkingConfig", Map.of("thinkingLevel", "low"));

        Map<String, Object> body = Map.of(
                "contents", List.of(Map.of("parts", List.of(Map.of("text", prompt)))),
                "generationConfig", generationConfig);
        String payload = json.writeValueAsString(body);

        String targetModel = model;
        HttpResponse<String> response = sendGeminiRequest(targetModel, payload);
        if (response.statusCode() == 400) {
            // Retry without thinkingConfig in case an older custom GEMINI_MODEL is configured.
            generationConfig.remove("thinkingConfig");
            payload = json.writeValueAsString(Map.of(
                    "contents", List.of(Map.of("parts", List.of(Map.of("text", prompt)))),
                    "generationConfig", generationConfig));
            response = sendGeminiRequest(targetModel, payload);
        }
        if ((response.statusCode() == 404 || response.statusCode() == 429 || response.statusCode() == 503)
                && !BACKUP_MODEL.equals(targetModel)) {
            log.warn("Gemini device helper returned HTTP {} for model {}, trying {}.",
                    response.statusCode(), targetModel, BACKUP_MODEL);
            targetModel = BACKUP_MODEL;
            response = sendGeminiRequest(targetModel, payload);
        }
        if (response.statusCode() < 200 || response.statusCode() >= 300) {
            log.warn("Gemini device helper returned HTTP {} for model {}.", response.statusCode(), targetModel);
            return null;
        }
        JsonNode root = json.readTree(response.body());
        JsonNode parts = root.path("candidates").path(0).path("content").path("parts");
        String text = extractTextPart(parts);
        if (text == null) {
            log.warn("Gemini device helper response contained no text part.");
            return null;
        }
        AiDtos.DeviceSuggestion parsed = parseSuggestion(stripCodeFence(text), description);
        if (parsed == null) {
            log.warn("Gemini device helper returned an unrecognized JSON structure.");
        }
        return parsed;
    }

    private HttpResponse<String> sendGeminiRequest(String targetModel, String payload) throws Exception {
        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(GEMINI_URL.formatted(targetModel)))
                .timeout(TIMEOUT)
                .header("Content-Type", "application/json")
                .header("x-goog-api-key", apiKey)
                .POST(HttpRequest.BodyPublishers.ofString(payload))
                .build();
        return httpClient.send(request, HttpResponse.BodyHandlers.ofString());
    }

    private static String extractTextPart(JsonNode parts) {
        if (!parts.isArray()) {
            return null;
        }
        String fallback = null;
        for (JsonNode part : parts) {
            JsonNode textNode = part.path("text");
            if (textNode.isString()) {
                if (!part.path("thought").asBoolean(false)) {
                    return textNode.asString();
                }
                fallback = textNode.asString();
            }
        }
        return fallback;
    }

    AiDtos.DeviceSuggestion parseSuggestion(String rawJson, String originalDescription) {
        try {
            JsonNode node = json.readTree(rawJson);
            if (!node.isObject()) {
                return null;
            }
            DeviceCategory category = parseCategory(node.path("category").asString(""));
            Condition condition = parseCondition(node.path("condition").asString(""));
            if (category == null || condition == null) {
                return null;
            }
            int quantity = clampQuantity(node.path("quantity").asInt(1));
            BigDecimal weight = sanitizeWeight(node.path("estimatedWeightKg"), category, quantity);
            String name = cleanText(node.path("name").asString(""), 120);
            if (name == null) {
                name = cleanText(originalDescription, 120);
            }
            String brand = cleanText(node.path("brand").asString(""), 80);
            String modelName = cleanText(node.path("model").asString(""), 80);
            String safetyNotes = cleanText(node.path("safetyNotes").asString(""), 500);
            String tip = cleanText(node.path("tip").asString(""), 300);
            if (tip == null) {
                tip = defaultTip(condition, category);
            }
            return new AiDtos.DeviceSuggestion(name, category, brand, modelName, condition, quantity, weight,
                    safetyNotes, tip, "AI");
        } catch (Exception exception) {
            return null;
        }
    }

    AiDtos.DeviceSuggestion suggestWithFallback(String description) {
        String lower = description.toLowerCase(Locale.ROOT);
        DeviceCategory category = detectCategory(lower);
        Condition condition = detectCondition(lower);
        int quantity = detectQuantity(lower);
        String brand = detectBrand(description);
        BigDecimal unitWeight = defaultUnitWeight(category);
        BigDecimal totalWeight = unitWeight.multiply(BigDecimal.valueOf(quantity)).stripTrailingZeros();
        String safetyNotes = detectSafetyNotes(lower, category);
        String name = buildFallbackName(description, brand, category);
        String tip = defaultTip(condition, category);
        return new AiDtos.DeviceSuggestion(name, category, brand, null, condition, quantity, totalWeight,
                safetyNotes, tip, "FALLBACK");
    }

    private static DeviceCategory detectCategory(String lower) {
        if (containsAny(lower, "swollen battery", "power bank", "ups battery", "lithium", "battery", "batteries")) {
            if (containsAny(lower, "laptop", "notebook", "macbook", "chromebook", "tablet", "ipad")) {
                return DeviceCategory.LAPTOPS_AND_TABLETS;
            }
            if (containsAny(lower, "phone", "iphone", "galaxy", "redmi", "pixel", "smartphone", "mobile")) {
                return DeviceCategory.MOBILE_PHONES;
            }
            return DeviceCategory.BATTERIES;
        }
        if (containsAny(lower, "laptop", "notebook", "macbook", "chromebook", "tablet", "ipad")) {
            return DeviceCategory.LAPTOPS_AND_TABLETS;
        }
        if (containsAny(lower, "phone", "iphone", "galaxy", "redmi", "smartphone", "mobile")) {
            return DeviceCategory.MOBILE_PHONES;
        }
        if (containsAny(lower, "desktop", "pc tower", "cpu", "workstation", "system unit")) {
            return DeviceCategory.DESKTOP_COMPUTERS;
        }
        if (containsAny(lower, "monitor", "display", "screen", "lcd", "led")) {
            return DeviceCategory.MONITORS;
        }
        if (containsAny(lower, "printer", "scanner", "photocopier", "inkjet", "laserjet")) {
            return DeviceCategory.PRINTERS_AND_SCANNERS;
        }
        if (containsAny(lower, "router", "modem", "switch", "wifi", "wi-fi", "access point", "network")) {
            return DeviceCategory.NETWORK_EQUIPMENT;
        }
        if (containsAny(lower, "charger", "cable", "adapter", "wire", "hdmi", "usb", "power cord")) {
            return DeviceCategory.CHARGERS_AND_CABLES;
        }
        if (containsAny(lower, "keyboard", "mouse", "webcam", "headset", "speaker", "headphone", "earphone", "mousepad")) {
            return DeviceCategory.COMPUTER_ACCESSORIES;
        }
        return DeviceCategory.OTHER_ELECTRONICS;
    }

    private static Condition detectCondition(String lower) {
        if (containsAny(lower, "swollen", "leaking", "cracked", "shattered", "burnt", "burned", "water damage", "damaged", "smashed")) {
            return Condition.DAMAGED;
        }
        if (containsAny(lower, "dead", "not working", "won't turn on", "wont turn on", "broken", "no power", "faulty")) {
            return Condition.NOT_WORKING;
        }
        if (containsAny(lower, "slow", "drains", "battery issue", "partially", "flicker", "dim", "some keys", "weak battery")) {
            return Condition.PARTIALLY_WORKING;
        }
        if (containsAny(lower, "working", "good condition", "works fine", "functional", "lightly used")) {
            return Condition.WORKING;
        }
        return Condition.NOT_WORKING;
    }

    private static int detectQuantity(String lower) {
        for (var entry : WORD_QUANTITIES.entrySet()) {
            if (Pattern.compile("\\b" + entry.getKey() + "\\b").matcher(lower).find()) {
                return entry.getValue();
            }
        }
        Matcher matcher = NUMBER_PATTERN.matcher(lower);
        while (matcher.find()) {
            int start = matcher.start();
            int end = matcher.end();
            String after = lower.substring(end).stripLeading();
            // Skip numbers that look like screen sizes, model numbers, or storage capacities.
            if (after.startsWith("inch") || after.startsWith("\"") || after.startsWith("gb") || after.startsWith("tb")
                    || after.startsWith("kg") || after.startsWith("w")) {
                continue;
            }
            if (start == 0 || lower.charAt(start - 1) == ' ') {
                int candidate = Integer.parseInt(matcher.group(1));
                if (candidate >= 1 && candidate <= 50) {
                    return candidate;
                }
            }
        }
        return 1;
    }

    private static String detectBrand(String description) {
        String lower = description.toLowerCase(Locale.ROOT);
        for (String brand : KNOWN_BRANDS) {
            if (Pattern.compile("\\b" + Pattern.quote(brand.toLowerCase(Locale.ROOT)) + "\\b").matcher(lower).find()) {
                return brand;
            }
        }
        return null;
    }

    private static String detectSafetyNotes(String lower, DeviceCategory category) {
        if (containsAny(lower, "swollen", "bulging", "leaking", "puff", "smoke", "burnt", "burned", "overheat")) {
            return "Damaged or swollen battery hazard: do not charge, puncture, or dismantle. Store in a cool, dry place and contact the center before transport.";
        }
        if (containsAny(lower, "cracked", "shattered", "broken screen", "broken glass")) {
            return "Cracked glass hazard: wrap or place the device in a protective bag to prevent cuts during handover.";
        }
        if (category == DeviceCategory.BATTERIES) {
            return "Tape battery terminals or pack batteries separately so terminals cannot short-circuit during handover.";
        }
        return null;
    }

    private static String buildFallbackName(String description, String brand, DeviceCategory category) {
        String trimmed = cleanText(description, 60);
        if (trimmed != null && trimmed.length() <= 45) {
            return Character.toUpperCase(trimmed.charAt(0)) + trimmed.substring(1);
        }
        String label = category.getLabel();
        return brand != null ? brand + " " + label.toLowerCase(Locale.ROOT) : label;
    }

    private static BigDecimal defaultUnitWeight(DeviceCategory category) {
        return switch (category) {
            case MOBILE_PHONES -> new BigDecimal("0.2");
            case LAPTOPS_AND_TABLETS -> new BigDecimal("1.8");
            case DESKTOP_COMPUTERS -> new BigDecimal("7.5");
            case MONITORS -> new BigDecimal("3.8");
            case PRINTERS_AND_SCANNERS -> new BigDecimal("5.5");
            case COMPUTER_ACCESSORIES -> new BigDecimal("0.4");
            case NETWORK_EQUIPMENT -> new BigDecimal("0.5");
            case CHARGERS_AND_CABLES -> new BigDecimal("0.25");
            case BATTERIES -> new BigDecimal("0.3");
            case OTHER_ELECTRONICS -> new BigDecimal("1.0");
        };
    }

    private static String defaultTip(Condition condition, DeviceCategory category) {
        if (category == DeviceCategory.MOBILE_PHONES || category == DeviceCategory.LAPTOPS_AND_TABLETS
                || category == DeviceCategory.DESKTOP_COMPUTERS) {
            return switch (condition) {
                case WORKING -> "Back up and wipe personal data before handover. Working devices are ideal for reuse.";
                case PARTIALLY_WORKING -> "Back up and remove personal data if safe. Ask the center whether this device can be repaired before recycling.";
                case NOT_WORKING, DAMAGED -> "Ask the center about safe data handling and material recovery. Keep damaged batteries out of household waste.";
            };
        }
        return switch (condition) {
            case WORKING -> "Working electronics can often be reused directly. Include matching cables if available.";
            case PARTIALLY_WORKING -> "Ask the center if repair or parts recovery is available before recycling.";
            case NOT_WORKING, DAMAGED -> "Hand over intact without dismantling so the center can recycle materials safely.";
        };
    }

    private static DeviceCategory parseCategory(String value) {
        try {
            return DeviceCategory.valueOf(value.strip().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException exception) {
            return null;
        }
    }

    private static Condition parseCondition(String value) {
        try {
            return Condition.valueOf(value.strip().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException exception) {
            return null;
        }
    }

    private static int clampQuantity(int quantity) {
        return Math.max(1, Math.min(1000, quantity));
    }

    private static BigDecimal sanitizeWeight(JsonNode weightNode, DeviceCategory category, int quantity) {
        BigDecimal fallback = defaultUnitWeight(category).multiply(BigDecimal.valueOf(quantity));
        if (weightNode == null || !weightNode.isNumber()) {
            return fallback.stripTrailingZeros();
        }
        BigDecimal parsed = weightNode.decimalValue().setScale(3, RoundingMode.HALF_UP);
        if (parsed.compareTo(MIN_WEIGHT) < 0 || parsed.compareTo(MAX_WEIGHT) > 0) {
            return fallback.stripTrailingZeros();
        }
        return parsed.stripTrailingZeros();
    }

    private static String cleanText(String text, int maxLength) {
        if (text == null || text.isBlank() || "null".equalsIgnoreCase(text.strip())) {
            return null;
        }
        String cleaned = text.strip();
        return cleaned.length() <= maxLength ? cleaned : cleaned.substring(0, maxLength).strip();
    }

    private static String stripCodeFence(String text) {
        String trimmed = text.strip();
        if (trimmed.startsWith("```")) {
            int firstNewline = trimmed.indexOf('\n');
            if (firstNewline > 0) {
                trimmed = trimmed.substring(firstNewline + 1);
            }
            if (trimmed.endsWith("```")) {
                trimmed = trimmed.substring(0, trimmed.length() - 3);
            }
        }
        return trimmed.strip();
    }

    private static boolean containsAny(String text, String... keywords) {
        for (String keyword : keywords) {
            if (text.contains(keyword)) {
                return true;
            }
        }
        return false;
    }
}

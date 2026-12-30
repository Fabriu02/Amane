package com.amane.infrastructure.adapter.out.mal;

import com.amane.domain.exception.DomainRuleViolationException;
import com.amane.domain.model.AnimeFormat;
import com.amane.domain.model.MalImportRowError;
import com.amane.domain.model.ParsedMalImportPayload;
import com.amane.domain.model.PortableAnimeListItem;
import com.amane.domain.model.RawMalImportEntry;
import com.amane.domain.model.WatchStatus;
import com.amane.domain.port.out.MalListFormatPort;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.zip.GZIPInputStream;
import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.parsers.ParserConfigurationException;
import org.springframework.stereotype.Component;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;
import org.xml.sax.ErrorHandler;
import org.xml.sax.InputSource;
import org.xml.sax.SAXException;
import org.xml.sax.SAXParseException;

/**
 * Deterministic MAL XML/XML.GZ/JSON parser with strict XXE hardening, gzip-bomb and size/entropy
 * limits, plus MAL XML serializer (F-IMP-001..002, ADR-011).
 */
@Component
public class MalListFormatAdapter implements MalListFormatPort {

    private static final int MAX_FILE_BYTES = 5 * 1024 * 1024;
    private static final int MAX_DECOMPRESSED_BYTES = 15 * 1024 * 1024;
    private static final int MAX_ENTRIES = 2500;
    private static final int BUFFER_SIZE = 8192;

    private final ObjectMapper objectMapper;

    public MalListFormatAdapter(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    @Override
    public ParsedMalImportPayload parseImportPayload(String filename, String contentType, byte[] rawBytes) {
        if (rawBytes == null || rawBytes.length == 0) {
            throw new DomainRuleViolationException("EMPTY_IMPORT_FILE", "Uploaded import file is empty.");
        }
        if (rawBytes.length > MAX_FILE_BYTES) {
            throw new DomainRuleViolationException(
                    "IMPORT_FILE_TOO_LARGE",
                    "Import file exceeds the 5 MB maximum size."
            );
        }

        byte[] payload = isGzip(filename, rawBytes) ? decompressGzip(rawBytes) : rawBytes;
        char firstNonWhitespace = firstNonWhitespaceChar(payload);
        if (firstNonWhitespace == '{' || firstNonWhitespace == '[') {
            return parseJson(payload);
        }
        if (firstNonWhitespace == '<') {
            return parseXml(payload);
        }
        throw new DomainRuleViolationException(
                "INVALID_IMPORT_FORMAT",
                "Unsupported import file format. Expected MAL XML, XML.GZ, or portable JSON."
        );
    }

    private boolean isGzip(String filename, byte[] rawBytes) {
        boolean magic = rawBytes.length >= 2
                && (rawBytes[0] & 0xFF) == 0x1F
                && (rawBytes[1] & 0xFF) == 0x8B;
        boolean gzExtension = filename != null && filename.toLowerCase(Locale.ROOT).endsWith(".gz");
        return magic || gzExtension;
    }

    private byte[] decompressGzip(byte[] rawBytes) {
        try (InputStream gzip = new GZIPInputStream(new ByteArrayInputStream(rawBytes));
             ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            byte[] buffer = new byte[BUFFER_SIZE];
            int total = 0;
            int read;
            while ((read = gzip.read(buffer)) != -1) {
                total += read;
                if (total > MAX_DECOMPRESSED_BYTES) {
                    throw new DomainRuleViolationException(
                            "IMPORT_DECOMPRESSED_LIMIT_EXCEEDED",
                            "Decompressed GZIP payload exceeds the 15 MB safety limit."
                    );
                }
                out.write(buffer, 0, read);
            }
            return out.toByteArray();
        } catch (DomainRuleViolationException ex) {
            throw ex;
        } catch (IOException ex) {
            throw new DomainRuleViolationException(
                    "INVALID_IMPORT_FORMAT",
                    "Invalid or unreadable GZIP import file."
            );
        }
    }

    private char firstNonWhitespaceChar(byte[] payload) {
        int index = 0;
        // Skip UTF-8 BOM when present
        if (payload.length >= 3
                && (payload[0] & 0xFF) == 0xEF
                && (payload[1] & 0xFF) == 0xBB
                && (payload[2] & 0xFF) == 0xBF) {
            index = 3;
        }
        while (index < payload.length) {
            char c = (char) (payload[index] & 0xFF);
            if (!Character.isWhitespace(c)) {
                return c;
            }
            index++;
        }
        return '\0';
    }

    private ParsedMalImportPayload parseXml(byte[] payload) {
        Document document;
        try {
            DocumentBuilderFactory dbf = DocumentBuilderFactory.newInstance();
            dbf.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            dbf.setFeature("http://xml.org/sax/features/external-general-entities", false);
            dbf.setFeature("http://xml.org/sax/features/external-parameter-entities", false);
            dbf.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
            dbf.setXIncludeAware(false);
            dbf.setExpandEntityReferences(false);
            dbf.setNamespaceAware(false);
            DocumentBuilder builder = dbf.newDocumentBuilder();
            builder.setErrorHandler(new StrictXmlErrorHandler());
            String xml = new String(payload, StandardCharsets.UTF_8);
            document = builder.parse(new InputSource(new StringReader(xml)));
        } catch (ParserConfigurationException | SAXException | IOException ex) {
            throw new DomainRuleViolationException(
                    "INVALID_IMPORT_FORMAT",
                    "Invalid or unsafe XML/JSON import file."
            );
        }

        Element root = document.getDocumentElement();
        if (root == null || !"myanimelist".equals(root.getTagName())) {
            throw new DomainRuleViolationException(
                    "INVALID_IMPORT_FORMAT",
                    "Expected <myanimelist> root element."
            );
        }

        List<Node> animeNodes = new ArrayList<>();
        NodeList children = root.getChildNodes();
        for (int i = 0; i < children.getLength(); i++) {
            Node child = children.item(i);
            if (child.getNodeType() == Node.ELEMENT_NODE && "anime".equals(child.getNodeName())) {
                animeNodes.add(child);
                if (animeNodes.size() > MAX_ENTRIES) {
                    throw new DomainRuleViolationException(
                            "IMPORT_LIMIT_EXCEEDED",
                            "Import payload exceeds the maximum of 2500 entries."
                    );
                }
            }
        }

        List<RawMalImportEntry> entries = new ArrayList<>();
        int rowNumber = 0;
        for (Node node : animeNodes) {
            rowNumber++;
            Element animeElement = (Element) node;
            entries.add(new RawMalImportEntry(
                    rowNumber,
                    null,
                    childText(animeElement, "series_animedb_id"),
                    null,
                    childText(animeElement, "series_title"),
                    childText(animeElement, "series_type"),
                    parseIntOrNull(childText(animeElement, "series_episodes")),
                    childText(animeElement, "my_status"),
                    parseIntOrNull(childText(animeElement, "my_watched_episodes")),
                    parseIntOrNull(childText(animeElement, "my_score")),
                    parseIntOrNull(childText(animeElement, "my_times_watched")),
                    childText(animeElement, "my_comments"),
                    null
            ));
        }
        return new ParsedMalImportPayload(entries, List.of());
    }

    private ParsedMalImportPayload parseJson(byte[] payload) {
        JsonNode root;
        try {
            root = objectMapper.readTree(new String(payload, StandardCharsets.UTF_8));
        } catch (JsonProcessingException ex) {
            throw new DomainRuleViolationException(
                    "INVALID_IMPORT_FORMAT",
                    "Invalid or unsafe XML/JSON import file."
            );
        }
        if (root == null || root.isNull() || root.isMissingNode()) {
            throw new DomainRuleViolationException(
                    "INVALID_IMPORT_FORMAT",
                    "Invalid or unsafe XML/JSON import file."
            );
        }

        JsonNode array;
        if (root.isArray()) {
            array = root;
        } else if (root.isObject() && root.has("items") && root.get("items").isArray()) {
            array = root.get("items");
        } else if (root.isObject() && root.has("list") && root.get("list").isArray()) {
            array = root.get("list");
        } else {
            throw new DomainRuleViolationException(
                    "INVALID_IMPORT_FORMAT",
                    "Unsupported import file format. Expected MAL XML, XML.GZ, or portable JSON."
            );
        }

        if (array.size() > MAX_ENTRIES) {
            throw new DomainRuleViolationException(
                    "IMPORT_LIMIT_EXCEEDED",
                    "Import payload exceeds the maximum of 2500 entries."
            );
        }

        List<RawMalImportEntry> entries = new ArrayList<>();
        List<MalImportRowError> parseErrors = new ArrayList<>();
        int rowNumber = 0;
        for (JsonNode element : array) {
            rowNumber++;
            if (!element.isObject()) {
                parseErrors.add(new MalImportRowError(
                        rowNumber,
                        null,
                        null,
                        "Import row must be a JSON object."
                ));
                continue;
            }
            JsonNode externalIds = element.path("externalIds");
            String malId = firstNonBlank(
                    jsonTextOrNull(externalIds, "malId"),
                    jsonTextOrNull(element, "malId")
            );
            String anilistId = firstNonBlank(
                    jsonTextOrNull(externalIds, "anilistId"),
                    jsonTextOrNull(element, "anilistId")
            );
            entries.add(new RawMalImportEntry(
                    rowNumber,
                    parseUuidOrNull(jsonTextOrNull(element, "animeId")),
                    malId,
                    anilistId,
                    firstNonBlank(
                            jsonTextOrNull(element, "canonicalTitle"),
                            jsonTextOrNull(element, "title")
                    ),
                    jsonTextOrNull(element, "format"),
                    jsonIntOrNull(element, "totalEpisodes"),
                    jsonTextOrNull(element, "status"),
                    jsonIntOrNull(element, "episodesWatched"),
                    jsonIntOrNull(element, "score"),
                    jsonIntOrNull(element, "rewatchCount"),
                    jsonTextOrNull(element, "notes"),
                    null
            ));
        }
        return new ParsedMalImportPayload(entries, parseErrors);
    }

    @Override
    public byte[] serializeMalXml(String username, List<PortableAnimeListItem> items) {
        List<PortableAnimeListItem> safeItems = items == null ? List.of() : items;
        int watching = 0;
        int completed = 0;
        int onHold = 0;
        int dropped = 0;
        int planning = 0;
        for (PortableAnimeListItem item : safeItems) {
            switch (item.status()) {
                case WATCHING -> watching++;
                case COMPLETED -> completed++;
                case ON_HOLD -> onHold++;
                case DROPPED -> dropped++;
                case PLANNING -> planning++;
            }
        }

        StringBuilder xml = new StringBuilder();
        xml.append("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n");
        xml.append("<myanimelist>\n");
        xml.append("  <myinfo>\n");
        xml.append("    <user_name>").append(escapeXml(username == null ? "" : username)).append("</user_name>\n");
        xml.append("    <user_export_type>1</user_export_type>\n");
        xml.append("    <user_total_anime>").append(safeItems.size()).append("</user_total_anime>\n");
        xml.append("    <user_total_watching>").append(watching).append("</user_total_watching>\n");
        xml.append("    <user_total_completed>").append(completed).append("</user_total_completed>\n");
        xml.append("    <user_total_onhold>").append(onHold).append("</user_total_onhold>\n");
        xml.append("    <user_total_dropped>").append(dropped).append("</user_total_dropped>\n");
        xml.append("    <user_total_plantowatch>").append(planning).append("</user_total_plantowatch>\n");
        xml.append("  </myinfo>\n");

        for (PortableAnimeListItem item : safeItems) {
            String malId = item.externalIds() == null ? null : item.externalIds().malId();
            String numericMalId = (malId != null && malId.matches("\\d+")) ? malId : "0";
            xml.append("  <anime>\n");
            xml.append("    <series_animedb_id>").append(numericMalId).append("</series_animedb_id>\n");
            xml.append("    <series_title>").append(cdata(item.canonicalTitle())).append("</series_title>\n");
            xml.append("    <series_type>").append(formatToMal(item.format())).append("</series_type>\n");
            xml.append("    <series_episodes>")
                    .append(item.totalEpisodes() == null ? 0 : item.totalEpisodes())
                    .append("</series_episodes>\n");
            xml.append("    <my_watched_episodes>").append(item.episodesWatched()).append("</my_watched_episodes>\n");
            xml.append("    <my_score>").append(item.score() == null ? 0 : item.score()).append("</my_score>\n");
            xml.append("    <my_status>").append(statusToMal(item.status())).append("</my_status>\n");
            xml.append("    <my_times_watched>").append(item.rewatchCount()).append("</my_times_watched>\n");
            xml.append("    <my_comments>").append(cdata(item.notes() == null ? "" : item.notes())).append("</my_comments>\n");
            xml.append("    <update_on_import>1</update_on_import>\n");
            xml.append("  </anime>\n");
        }
        xml.append("</myanimelist>\n");
        return xml.toString().getBytes(StandardCharsets.UTF_8);
    }

    private String formatToMal(AnimeFormat format) {
        if (format == null) {
            return "TV";
        }
        return switch (format) {
            case TV -> "TV";
            case MOVIE -> "Movie";
            case OVA -> "OVA";
            case ONA -> "ONA";
            case SPECIAL -> "Special";
        };
    }

    private String statusToMal(WatchStatus status) {
        if (status == null) {
            return "Plan to Watch";
        }
        return switch (status) {
            case WATCHING -> "Watching";
            case COMPLETED -> "Completed";
            case ON_HOLD -> "On-Hold";
            case DROPPED -> "Dropped";
            case PLANNING -> "Plan to Watch";
        };
    }

    private String cdata(String value) {
        String safe = value == null ? "" : value;
        String split = safe.replace("]]>", "]]]]><![CDATA[>");
        return "<![CDATA[" + split + "]]>";
    }

    private String escapeXml(String value) {
        return value
                .replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;")
                .replace("\"", "&quot;")
                .replace("'", "&apos;");
    }

    private String childText(Element parent, String tagName) {
        NodeList nodes = parent.getElementsByTagName(tagName);
        if (nodes == null || nodes.getLength() == 0) {
            return null;
        }
        String text = nodes.item(0).getTextContent();
        if (text == null) {
            return null;
        }
        String trimmed = text.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private Integer parseIntOrNull(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        try {
            return Integer.parseInt(raw.trim());
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    private UUID parseUuidOrNull(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        try {
            return UUID.fromString(raw.trim());
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }

    private String jsonTextOrNull(JsonNode node, String field) {
        if (node == null || node.isMissingNode() || node.isNull() || !node.isObject()) {
            return null;
        }
        JsonNode child = node.path(field);
        if (child.isMissingNode() || child.isNull() || !child.isValueNode()) {
            return null;
        }
        String text = child.asText();
        if (text == null) {
            return null;
        }
        String trimmed = text.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private Integer jsonIntOrNull(JsonNode node, String field) {
        String text = jsonTextOrNull(node, field);
        if (text == null) {
            return null;
        }
        return parseIntOrNull(text);
    }

    private String firstNonBlank(String... values) {
        for (String value : values) {
            if (value != null && !value.isBlank()) {
                return value;
            }
        }
        return null;
    }

    private static final class StrictXmlErrorHandler implements ErrorHandler {

        @Override
        public void warning(SAXParseException exception) {
            // ignore warnings
        }

        @Override
        public void error(SAXParseException exception) throws SAXException {
            throw exception;
        }

        @Override
        public void fatalError(SAXParseException exception) throws SAXException {
            throw exception;
        }
    }
}

package servicio;

import java.io.*;
import java.nio.charset.*;
import java.nio.file.*;

public class HtmlTagRemovalService {

    private static final Charset OUTPUT_CHARSET = StandardCharsets.UTF_8;

    public void removeHtmlTags(Path inputHtml, Path outputTxt) throws IOException {
        Path parent = outputTxt.toAbsolutePath().normalize().getParent();
        if (parent != null) Files.createDirectories(parent);

        // Intentamos con UTF-8 primero (pero SIN crashear: REPLACE)
        if (tryRemoveWithDecoder(inputHtml, outputTxt, StandardCharsets.UTF_8)) return;

        // Si quieres, segundo intento con Windows-1252
        if (tryRemoveWithDecoder(inputHtml, outputTxt, Charset.forName("windows-1252"))) return;

        // Último recurso: ISO-8859-1 (muy común en HTML viejos)
        tryRemoveWithDecoder(inputHtml, outputTxt, StandardCharsets.ISO_8859_1);
    }

    private boolean tryRemoveWithDecoder(Path inputHtml, Path outputTxt, Charset charset) throws IOException {
        CharsetDecoder decoder = charset.newDecoder()
                .onMalformedInput(CodingErrorAction.REPLACE)
                .onUnmappableCharacter(CodingErrorAction.REPLACE);

        try (InputStream in = Files.newInputStream(inputHtml);
             Reader reader = new InputStreamReader(in, decoder);
             Writer writer = Files.newBufferedWriter(outputTxt, OUTPUT_CHARSET,
                     StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING)) {

            stripTagsAndDecodeEntities(reader, writer);
            return true;
        }
    }

    private void stripTagsAndDecodeEntities(Reader reader, Writer writer) throws IOException {
        char[] buf = new char[64 * 1024];
        boolean inTag = false;

        StringBuilder entity = new StringBuilder(16);
        boolean inEntity = false;

        int n;
        while ((n = reader.read(buf)) != -1) {
            for (int i = 0; i < n; i++) {
                char c = buf[i];

                if (inTag) {
                    if (c == '>') inTag = false;
                    continue;
                }
                if (c == '<') {
                    if (inEntity) {
                        writer.write(entity.toString());
                        entity.setLength(0);
                        inEntity = false;
                    }
                    inTag = true;
                    continue;
                }

                if (inEntity) {
                    entity.append(c);
                    if (c == ';' || entity.length() > 12) {
                        writer.write(decodeEntity(entity.toString()));
                        entity.setLength(0);
                        inEntity = false;
                    }
                    continue;
                } else if (c == '&') {
                    inEntity = true;
                    entity.append(c);
                    continue;
                }

                writer.write(c);
            }
        }

        if (inEntity && entity.length() > 0) {
            writer.write(entity.toString());
        }
    }

    private String decodeEntity(String e) {
        if (e.startsWith("&#")) {
            try {
                if (e.startsWith("&#x") || e.startsWith("&#X")) {
                    int code = Integer.parseInt(e.substring(3, e.length() - 1), 16);
                    return String.valueOf((char) code);
                } else {
                    int code = Integer.parseInt(e.substring(2, e.length() - 1));
                    return String.valueOf((char) code);
                }
            } catch (Exception ex) {
                return e;
            }
        }

        return switch (e) {
            case "&nbsp;", "&#160;" -> " ";
            case "&aacute;" -> "á";
            case "&eacute;" -> "é";
            case "&iacute;" -> "í";
            case "&oacute;" -> "ó";
            case "&uacute;" -> "ú";
            case "&Aacute;" -> "Á";
            case "&Eacute;" -> "É";
            case "&Iacute;" -> "Í";
            case "&Oacute;" -> "Ó";
            case "&Uacute;" -> "Ú";
            case "&ntilde;" -> "ñ";
            case "&Ntilde;" -> "Ñ";
            case "&uuml;" -> "ü";
            case "&Uuml;" -> "Ü";
            case "&quot;" -> "\"";
            case "&amp;" -> "&";
            case "&lt;" -> "<";
            case "&gt;" -> ">";
            default -> e;
        };
    }
}

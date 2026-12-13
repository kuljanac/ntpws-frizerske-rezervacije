package hr.tvz.salon.cms;

import hr.tvz.salon.booking.BookingException;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Locale;
import javax.imageio.ImageIO;
import javax.imageio.stream.MemoryCacheImageInputStream;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.multipart.MultipartFile;

record NewsImage(String mediaType, byte[] data, String altText) {
    private static final int MAX_BYTES = 2 * 1024 * 1024;
    private static final int MAX_PIXELS = 8_000_000;

    static NewsImage read(MultipartFile upload, String altText) {
        if (upload.getSize() > MAX_BYTES) {
            throw new BookingException(HttpStatus.PAYLOAD_TOO_LARGE, "error.slika_smije_imati_najvise_2_mb");
        }
        try (var source = upload.getInputStream(); var input = new MemoryCacheImageInputStream(source)) {
            var readers = ImageIO.getImageReaders(input);
            if (!readers.hasNext()) {
                throw invalidFormat();
            }
            var reader = readers.next();
            try {
                String format = reader.getFormatName().toLowerCase(Locale.ROOT);
                if (!format.equals("png") && !format.equals("jpeg")) {
                    throw invalidFormat();
                }
                String media = "image/" + format;
                if (!media.equals(upload.getContentType())) {
                    throw invalidFormat();
                }
                reader.setInput(input, true, true);
                if ((long) reader.getWidth(0) * reader.getHeight(0) > MAX_PIXELS) {
                    throw new BookingException(HttpStatus.BAD_REQUEST, "error.slika_smije_imati_najvise_8_megapiksela");
                }
                var output = new ByteArrayOutputStream();
                // Encode decoded pixels only. The original filename, metadata and source bytes are discarded.
                if (!ImageIO.write(reader.read(0), format, output)) {
                    throw invalidFormat();
                }
                if (output.size() > MAX_BYTES) {
                    throw new BookingException(HttpStatus.PAYLOAD_TOO_LARGE, "error.obradena_slika_prelazi_2_mb");
                }
                return new NewsImage(media, output.toByteArray(), altText.strip());
            } finally {
                reader.dispose();
            }
        } catch (IOException | IllegalArgumentException ex) {
            throw invalidFormat();
        }
    }

    ResponseEntity<byte[]> response() {
        return ResponseEntity.ok().contentType(MediaType.parseMediaType(mediaType))
            .cacheControl(CacheControl.noStore()).header("X-Content-Type-Options", "nosniff").body(data);
    }

    private static BookingException invalidFormat() {
        return new BookingException(HttpStatus.UNSUPPORTED_MEDIA_TYPE, "error.odaberite_valjanu_jpeg_ili_png_sliku");
    }
}

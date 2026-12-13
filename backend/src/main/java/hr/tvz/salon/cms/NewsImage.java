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

/**
 * Slika vijesti kakva se sprema u tablicu {@code news_images}: vrsta (image/png ili image/jpeg), bajtovi
 * i opis za čitače zaslona (alt). {@link #read} provjerava prenesenu datoteku po stvarnom sadržaju, a
 * {@link #response} je vraća pregledniku sa sigurnim zaglavljima.
 */
record NewsImage(String mediaType, byte[] data, String altText) {
    private static final int MAX_BYTES = 2 * 1024 * 1024;
    private static final int MAX_PIXELS = 8_000_000;

    /**
     * Provjera i ponovno kodiranje prenesene slike:
     * <ol>
     *   <li>datoteka veća od 2 MB odbija se (413);</li>
     *   <li>ImageIO prepoznaje format po sadržaju datoteke, a ne po nastavku imena; prihvaćaju se samo PNG
     *       i JPEG, a deklarirani {@code Content-Type} mora odgovarati stvarnom formatu (inače 415);</li>
     *   <li>širina i visina čitaju se iz zaglavlja prije dekodiranja piksela, pa se slika veća od 8 MP odbija
     *       (400) prije nego što zauzme memoriju;</li>
     *   <li>slika se dekodira i ponovno kodira, pa se ime datoteke, metapodaci i eventualni skriveni
     *       sadržaj odbacuju;</li>
     *   <li>i ponovno kodirana slika smije imati najviše 2 MB (413).</li>
     * </ol>
     * Datoteka koja se ne može pročitati kao slika daje 415. Slika se sprema u bazu, a ne u mapu na
     * disku, pa se prenesena datoteka nikad ne može izvršiti na poslužitelju.
     */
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

    /**
     * Odgovor sa slikom: {@code Content-Type} prema spremljenoj vrsti, {@code Cache-Control: no-store}
     * (preglednik ne sprema kopiju) i {@code X-Content-Type-Options: nosniff} (preglednik ne pogađa vrstu
     * sadržaja, nego vjeruje zaglavlju).
     */
    ResponseEntity<byte[]> response() {
        return ResponseEntity.ok().contentType(MediaType.parseMediaType(mediaType))
            .cacheControl(CacheControl.noStore()).header("X-Content-Type-Options", "nosniff").body(data);
    }

    private static BookingException invalidFormat() {
        return new BookingException(HttpStatus.UNSUPPORTED_MEDIA_TYPE, "error.odaberite_valjanu_jpeg_ili_png_sliku");
    }
}

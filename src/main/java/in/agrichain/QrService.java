package in.agrichain;

import com.google.zxing.*;
import com.google.zxing.client.j2se.*;
import com.google.zxing.common.HybridBinarizer;
import com.google.zxing.qrcode.QRCodeWriter;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;
import javax.imageio.ImageIO;
import java.io.*;
import java.net.URI;
import java.util.*;
import java.util.regex.Pattern;

@Service
public class QrService {
    private final String base;
    private static final Pattern CODE = Pattern.compile("AC-(?:[0-9]{4}|[0-9A-F]{10})");
    QrService(@Value("${agrichain.base-url}") String baseUrl) {
        URI uri = URI.create(baseUrl);
        if (uri.getHost() == null || !Set.of("https","http").contains(uri.getScheme())
                || uri.getUserInfo() != null || uri.getQuery() != null || uri.getFragment() != null)
            throw new IllegalArgumentException("Set AGRICHAIN_BASE_URL to an HTTP or HTTPS base URL.");
        base = baseUrl.replaceFirst("/+$","");
    }

    String url(String code) { return base + "/trace/" + code; }

    byte[] generate(String code) {
        try (var out = new ByteArrayOutputStream()) {
            var matrix = new QRCodeWriter().encode(url(code), BarcodeFormat.QR_CODE, 480, 480,
                    Map.of(EncodeHintType.MARGIN,4, EncodeHintType.CHARACTER_SET,"UTF-8"));
            MatrixToImageWriter.writeToStream(matrix, "PNG", out);
            return out.toByteArray();
        } catch (WriterException | IOException e) {
            throw new IllegalStateException("Could not generate QR label", e);
        }
    }

    String extract(String raw) {
        String value = raw.strip();
        if (value.matches("(?i)https?://.*")) {
            var uri = URI.create(value);
            String path = uri.getPath();
            if (path == null || !path.contains("/trace/")) throw new IllegalArgumentException();
            value = path.substring(path.lastIndexOf("/trace/")+7);
        }
        String code = BatchService.normalize(value);
        if (!CODE.matcher(code).matches()) throw new IllegalArgumentException();
        return code; // Never navigate to a URL supplied in a QR image.
    }

    synchronized String scan(MultipartFile photo) {
        try (var bytes = photo.getInputStream(); var stream = ImageIO.createImageInputStream(bytes)) {
            var readers = ImageIO.getImageReaders(stream);
            if (!readers.hasNext()) throw new IllegalArgumentException();
            var reader = readers.next();
            try {
                reader.setInput(stream);
                if (!Set.of("png","jpeg","jpg").contains(reader.getFormatName().toLowerCase(Locale.ROOT))
                        || (long) reader.getWidth(0)*reader.getHeight(0)>16_000_000L)
                    throw new IllegalArgumentException();
                // Subsample camera photos while decoding to bound peak memory on small servers.
                var parameters = reader.getDefaultReadParam();
                int stride = (Math.max(reader.getWidth(0),reader.getHeight(0)) + 1599) / 1600;
                parameters.setSourceSubsampling(stride,stride,0,0);
                var image = new BufferedImageLuminanceSource(reader.read(0,parameters));
                var bitmap = new BinaryBitmap(new HybridBinarizer(image));
                return extract(new MultiFormatReader().decode(bitmap, Map.of(
                        DecodeHintType.TRY_HARDER, true, DecodeHintType.POSSIBLE_FORMATS,
                        List.of(BarcodeFormat.QR_CODE))).getText());
            } finally { reader.dispose(); }
        } catch (ReaderException | IOException | RuntimeException ex) {
            throw new IllegalArgumentException("No AgriChain QR found. Try a clear JPG or PNG under 5 MB and 16 megapixels.");
        }
    }
}

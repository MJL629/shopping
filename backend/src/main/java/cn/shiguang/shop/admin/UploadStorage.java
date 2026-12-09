// AI 辅助实现（Codex、ZCode）。后台图片上传：校验内容、生成安全文件名，并把保存目录发布为静态资源。
package cn.shiguang.shop.admin;

import cn.shiguang.shop.ShopProperties;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.Duration;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import javax.imageio.ImageIO;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * 上传图片的保存与访问。
 *
 * <p>只接受内容真实可读的 JPEG、PNG：文件名由服务器生成，不使用用户提交的文件名；不接受 SVG，因为 SVG 可以内嵌脚本。
 */
@Component
public class UploadStorage implements WebMvcConfigurer {
  /** 单张图片的大小上限。 */
  static final long MAX_BYTES = 4L * 1024 * 1024;

  /** 图片边长与总像素的上限，避免解码超大图片占满内存。 */
  private static final int MAX_EDGE = 6000;

  private static final long MAX_PIXELS = 20_000_000L;

  /** 上传后可以通过 /uploads/... 访问。 */
  private static final Logger log = LoggerFactory.getLogger(UploadStorage.class);

  private final Path directory;

  public UploadStorage(ShopProperties properties) throws IOException {
    directory = Path.of(properties.uploadDir()).toAbsolutePath().normalize();
    Files.createDirectories(directory);
  }

  /** 把保存目录映射为 /uploads/**，并允许浏览器缓存一天。 */
  @Override
  public void addResourceHandlers(ResourceHandlerRegistry registry) {
    registry
        .addResourceHandler("/uploads/**")
        .addResourceLocations(directory.toUri().toString())
        .setCacheControl(CacheControl.maxAge(Duration.ofDays(1)));
  }

  /** 校验并保存一张图片，返回可以直接用作页面图片地址的站内路径。 */
  public String store(MultipartFile file) throws IOException {
    if (file.isEmpty() || file.getSize() > MAX_BYTES) {
      throw invalid("请选择不超过4MB的JPEG或PNG图片");
    }
    byte[] bytes = file.getBytes();
    String extension = inspect(bytes);
    String name = UUID.randomUUID() + "." + extension;
    Path target = directory.resolve(name).normalize();
    if (!target.getParent().equals(directory)) throw invalid("图片文件名无效");
    Files.write(target, bytes, StandardOpenOption.CREATE_NEW);
    return "/uploads/" + name;
  }

  /** 读取图片头信息确认格式和尺寸，返回应使用的扩展名；无法识别或超出限制时拒绝。 */
  private String inspect(byte[] bytes) throws IOException {
    try (var input = ImageIO.createImageInputStream(new ByteArrayInputStream(bytes))) {
      var readers = ImageIO.getImageReaders(input);
      if (!readers.hasNext()) throw invalid("文件内容不是可识别的JPEG或PNG图片");
      var reader = readers.next();
      try {
        reader.setInput(input);
        String format = reader.getFormatName().toLowerCase(Locale.ROOT);
        if (!List.of("jpeg", "jpg", "png").contains(format)) {
          throw invalid("仅支持JPEG和PNG图片");
        }
        int width = reader.getWidth(0), height = reader.getHeight(0);
        if (width < 1 || height < 1 || width > MAX_EDGE || height > MAX_EDGE) {
          throw invalid("图片尺寸过大，请使用6000像素以内的图片");
        }
        if ((long) width * height > MAX_PIXELS) {
          throw invalid("图片尺寸过大，请使用6000像素以内的图片");
        }
        // 实际解码一次：内容损坏的文件会在这里抛出异常。
        reader.read(0);
        return format.equals("png") ? "png" : "jpg";
      } finally {
        reader.dispose();
      }
    } catch (ResponseStatusException error) {
      throw error;
    } catch (Exception error) {
      throw invalid("图片已损坏，请重新选择");
    }
  }

  private ResponseStatusException invalid(String reason) {
    // 被拒绝的上传写入日志，便于排查问题，也可作为安全审计的依据。
    log.warn("图片上传被拒绝：{}", reason);
    return new ResponseStatusException(HttpStatus.BAD_REQUEST, reason);
  }
}

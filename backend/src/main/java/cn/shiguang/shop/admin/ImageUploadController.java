// AI 辅助实现（Codex、ZCode）。后台图片上传接口；路径由 SecurityConfiguration 限定为仅管理员可访问。
package cn.shiguang.shop.admin;

import java.io.IOException;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

/** 商品图片上传：接收 multipart/form-data 中的 file 字段，返回生成的站内图片路径。 */
@RestController
public class ImageUploadController {
  private final UploadStorage uploads;

  public ImageUploadController(UploadStorage uploads) {
    this.uploads = uploads;
  }

  @PostMapping(value = "/api/admin/images", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
  @ResponseStatus(HttpStatus.CREATED)
  public Map<String, String> upload(@RequestParam("file") MultipartFile file) throws IOException {
    return Map.of("imageUrl", uploads.store(file));
  }
}

// AI 辅助测试（ZCode）。核对迁移脚本写入的商品目录数据是否自洽。
package cn.shiguang.shop;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;

@SpringBootTest(
    properties = {
      "spring.datasource.url=jdbc:h2:mem:catalogdata;MODE=MySQL;DB_CLOSE_DELAY=-1",
      "spring.datasource.username=sa",
      "spring.datasource.password=",
      "spring.datasource.driver-class-name=org.h2.Driver"
    })
class CatalogDataTest {
  @Autowired JdbcClient jdbc;

  @Test
  void everyActiveProductHasAPriceStockAndALocalImage() {
    List<Map<String, Object>> rows =
        jdbc.sql(
                "SELECT id, price, stock, image_url, source_type FROM product"
                    + " WHERE active=TRUE ORDER BY id")
            .query()
            .listOfRows();
    assertThat(rows).hasSizeGreaterThan(100);
    for (Map<String, Object> row : rows) {
      String product = "商品 " + row.get("id");
      assertThat((BigDecimal) row.get("price")).as(product + " 的价格").isPositive();
      assertThat((Integer) row.get("stock")).as(product + " 的库存").isNotNegative();
      // 所有在售图片都随应用保存：要么是内置图片，要么是上传目录里生成的文件名。
      assertThat((String) row.get("image_url"))
          .as(product + " 的图片")
          .matches("/images/[A-Za-z0-9_./-]+|/uploads/[a-f0-9-]{36}\\.(png|jpg)");
      assertThat((String) row.get("source_type"))
          .isIn("ORIGINAL", "DUMMYJSON", "OPEN_LIBRARY", "MERCHANT_CATALOG");
    }
  }

  @Test
  void bookDescriptionsDescribeTheLocalIllustratedCovers() {
    // V13 之后不应再出现“封面按来源直接引用”的旧说明。
    assertThat(
            jdbc.sql("SELECT COUNT(*) FROM product WHERE description LIKE '%封面按来源%'")
                .query(Long.class)
                .single())
        .isZero();
    assertThat(
            jdbc.sql(
                    "SELECT COUNT(*) FROM product WHERE source_type='OPEN_LIBRARY'"
                        + " AND description LIKE '%封面为本站原创书目示意设计%'")
                .query(Long.class)
                .single())
        .isEqualTo(32);
  }
}

package com.apparel.erp;

import com.apparel.erp.auth.domain.User;
import com.apparel.erp.auth.mapper.UserMapper;
import com.apparel.erp.catalog.dto.AddSkusToSpuRequest;
import com.apparel.erp.catalog.dto.CreateSkuItemRequest;
import com.apparel.erp.catalog.dto.SkuLookupItem;
import com.apparel.erp.catalog.dto.SkuResponse;
import com.apparel.erp.catalog.dto.SpuBatchMatrixRequest;
import com.apparel.erp.catalog.dto.SpuResponse;
import com.apparel.erp.catalog.dto.UpdateSkuImageRequest;
import com.apparel.erp.catalog.dto.UpdateSpuRequest;
import com.apparel.erp.catalog.service.SpuService;
import com.apparel.erp.common.exception.BusinessException;
import com.apparel.erp.common.response.PageResponse;
import com.apparel.erp.common.security.JwtTokenProvider;
import com.apparel.erp.inventory.dto.InventoryOverviewItem;
import com.apparel.erp.inventory.service.InventoryQueryService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;

import java.io.IOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class ProductImageSqlServerIntegrationTest {

    private static final byte[] MINIMAL_PNG = new byte[]{
            (byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A,
            0x00, 0x00, 0x00, 0x0D, 0x49, 0x48, 0x44, 0x52
    };

    private static final byte[] MINIMAL_JPEG = new byte[]{
            (byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0,
            0x00, 0x10, 0x4A, 0x46, 0x49, 0x46, 0x00, 0x01
    };

    private static final byte[] MINIMAL_WEBP = new byte[]{
            'R', 'I', 'F', 'F', 0x24, 0x00, 0x00, 0x00,
            'W', 'E', 'B', 'P', 'V', 'P', '8', ' '
    };

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private JwtTokenProvider jwtTokenProvider;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private UserMapper userMapper;

    @Autowired
    private SpuService spuService;

    @Autowired
    private InventoryQueryService inventoryQueryService;

    @Value("${app.upload.dir:./target/test-uploads}")
    private String uploadDir;

    private String authHeader;
    private final List<Path> uploadedFilesToCleanup = new ArrayList<>();

    @BeforeEach
    void setUpAuth() {
        User admin = userMapper.findByUsername("testadmin")
                .orElseThrow(() -> new IllegalStateException("AdminInitializer should have created testadmin"));
        String token = jwtTokenProvider.generateToken(admin.getId(), admin.getUsername());
        authHeader = "Bearer " + token;
    }

    @AfterEach
    void cleanUpUploadedFiles() throws IOException {
        for (Path path : uploadedFilesToCleanup) {
            Files.deleteIfExists(path);
        }
        uploadedFilesToCleanup.clear();
    }

    @Test
    @DisplayName("Flyway V3__add_product_images.sql migrates successfully and adds image_url columns to spus and skus")
    void flywayV3MigrationShouldAddImageUrlColumns() {
        Integer appliedCount = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM dbo.flyway_schema_history WHERE version = '3' AND success = 1",
                Integer.class);
        assertThat(appliedCount).isEqualTo(1);

        List<Map<String, Object>> columns = jdbcTemplate.queryForList(
                "SELECT TABLE_NAME, COLUMN_NAME, DATA_TYPE, CHARACTER_MAXIMUM_LENGTH, IS_NULLABLE "
                        + "FROM INFORMATION_SCHEMA.COLUMNS "
                        + "WHERE TABLE_SCHEMA = 'dbo' AND TABLE_NAME IN ('spus', 'skus') AND COLUMN_NAME = 'image_url' "
                        + "ORDER BY TABLE_NAME ASC");
        assertThat(columns).hasSize(2);
        for (Map<String, Object> col : columns) {
            assertThat(col.get("DATA_TYPE")).isEqualTo("nvarchar");
            assertThat(col.get("CHARACTER_MAXIMUM_LENGTH")).isEqualTo(500);
            assertThat(col.get("IS_NULLABLE")).isEqualTo("YES");
        }
    }

    @Test
    @DisplayName("Product image upload enforces JWT, 5MB limit, extension + magic bytes, UUID rename, and public GET /uploads/**")
    void uploadProductImageSecurityAndStaticServingShouldWork() throws Exception {
        // 1. Upload without JWT -> 401
        MockMultipartFile unauthPng = new MockMultipartFile("file", "sample.png", "image/png", MINIMAL_PNG);
        mockMvc.perform(multipart("/api/v1/uploads/product-image").file(unauthPng))
                .andExpect(status().isUnauthorized());

        // 2. Valid PNG upload (with malicious original filename) -> 200 + UUID renamed
        MockMultipartFile validPng = new MockMultipartFile("file", "../../evil-name.PNG", "image/png", MINIMAL_PNG);
        MvcResult pngResult = mockMvc.perform(multipart("/api/v1/uploads/product-image")
                        .file(validPng)
                        .header(HttpHeaders.AUTHORIZATION, authHeader))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.imageUrl").isString())
                .andReturn();

        String pngUrl = extractImageUrl(pngResult);
        assertThat(pngUrl).startsWith("/uploads/products/").endsWith(".png");
        assertThat(pngUrl).doesNotContain("evil-name").doesNotContain("..");
        trackForCleanup(pngUrl);

        // 3. Unauthenticated GET /uploads/products/{uuid}.png -> 200 with exact bytes
        mockMvc.perform(get(pngUrl))
                .andExpect(status().isOk())
                .andExpect(content().bytes(MINIMAL_PNG));

        // 4. Non-GET to /uploads/** without JWT -> 401
        mockMvc.perform(post("/uploads/products/test.png"))
                .andExpect(status().isUnauthorized());

        // 5. Valid JPEG & WebP uploads -> 200
        MockMultipartFile validJpeg = new MockMultipartFile("file", "photo.jpeg", "image/jpeg", MINIMAL_JPEG);
        MvcResult jpegResult = mockMvc.perform(multipart("/api/v1/uploads/product-image")
                        .file(validJpeg)
                        .header(HttpHeaders.AUTHORIZATION, authHeader))
                .andExpect(status().isOk())
                .andReturn();
        String jpegUrl = extractImageUrl(jpegResult);
        assertThat(jpegUrl).startsWith("/uploads/products/").endsWith(".jpg");
        trackForCleanup(jpegUrl);

        mockMvc.perform(get(jpegUrl))
                .andExpect(status().isOk())
                .andExpect(content().bytes(MINIMAL_JPEG));

        MockMultipartFile validWebp = new MockMultipartFile("file", "photo.webp", "image/webp", MINIMAL_WEBP);
        MvcResult webpResult = mockMvc.perform(multipart("/api/v1/uploads/product-image")
                        .file(validWebp)
                        .header(HttpHeaders.AUTHORIZATION, authHeader))
                .andExpect(status().isOk())
                .andReturn();
        String webpUrl = extractImageUrl(webpResult);
        assertThat(webpUrl).startsWith("/uploads/products/").endsWith(".webp");
        trackForCleanup(webpUrl);

        // 6. Illegal format: SVG -> 400
        MockMultipartFile svgFile = new MockMultipartFile(
                "file", "xss.svg", "image/svg+xml",
                "<svg xmlns='http://www.w3.org/2000/svg'><script>alert(1)</script></svg>".getBytes(StandardCharsets.UTF_8));
        mockMvc.perform(multipart("/api/v1/uploads/product-image")
                        .file(svgFile)
                        .header(HttpHeaders.AUTHORIZATION, authHeader))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("INVALID_IMAGE_FORMAT"));

        // 7. Illegal format: fake PNG (wrong magic bytes) -> 400
        MockMultipartFile fakePng = new MockMultipartFile(
                "file", "fake.png", "image/png",
                "<html><body>not a png</body></html>".getBytes(StandardCharsets.UTF_8));
        mockMvc.perform(multipart("/api/v1/uploads/product-image")
                        .file(fakePng)
                        .header(HttpHeaders.AUTHORIZATION, authHeader))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("INVALID_IMAGE_FORMAT"));

        // 8. Illegal format: mismatched extension (.jpg with PNG magic bytes) -> 400
        MockMultipartFile mismatched = new MockMultipartFile("file", "mismatch.jpg", "image/jpeg", MINIMAL_PNG);
        mockMvc.perform(multipart("/api/v1/uploads/product-image")
                        .file(mismatched)
                        .header(HttpHeaders.AUTHORIZATION, authHeader))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("INVALID_IMAGE_FORMAT"));

        // 9. Oversized file (> 5MB) -> 400
        byte[] oversizedBytes = new byte[(5 * 1024 * 1024) + 1];
        System.arraycopy(MINIMAL_PNG, 0, oversizedBytes, 0, MINIMAL_PNG.length);
        MockMultipartFile oversized = new MockMultipartFile("file", "huge.png", "image/png", oversizedBytes);
        mockMvc.perform(multipart("/api/v1/uploads/product-image")
                        .file(oversized)
                        .header(HttpHeaders.AUTHORIZATION, authHeader))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("FILE_TOO_LARGE"));
    }

    @Test
    @DisplayName("SPU/SKU imageUrl write, URL validation, PATCH /skus/{id}/image, and COALESCE fallback in lookup & inventories")
    void spuAndSkuImageUrlValidationCrudAndFallbackShouldWork() throws Exception {
        String spuImg = "/uploads/products/11111111-1111-1111-1111-111111111111.png";
        String sku1Img = "/uploads/products/22222222-2222-2222-2222-222222222222.jpg";
        String sku2NewImg = "/uploads/products/33333333-3333-3333-3333-333333333333.webp";
        String sku3Img = "/uploads/products/44444444-4444-4444-4444-444444444444.png";
        String spuUpdatedImg = "/uploads/products/55555555-5555-5555-5555-555555555555.jpg";

        // 1. Illegal URLs rejected with 400 on createSpuBatchMatrix
        for (String badUrl : List.of(
                "https://evil.example.com/pic.png",
                "javascript:alert(1)",
                "/uploads/products/../secret.txt",
                "/uploads/products/"
        )) {
            assertThatThrownBy(() -> spuService.createSpuBatchMatrix(new SpuBatchMatrixRequest(
                    "SPU-BAD-IMG",
                    "不合法圖片測試",
                    "上衣",
                    null,
                    badUrl,
                    List.of(new CreateSkuItemRequest("SKU-BAD-1", "黑色", "M", new BigDecimal("590.00"), null))
            )))
                    .isInstanceOf(BusinessException.class)
                    .satisfies(ex -> assertThat(((BusinessException) ex).getStatus()).isEqualTo(HttpStatus.BAD_REQUEST));
        }

        // 2. Create SPU with spuImg; SKU1 has sku1Img, SKU2 has null
        SpuResponse created = spuService.createSpuBatchMatrix(new SpuBatchMatrixRequest(
                "SPU-IMG-001",
                "針織開襟衫",
                "上衣",
                "商品圖片測試",
                spuImg,
                List.of(
                        new CreateSkuItemRequest("IMG-BLK-S", "黑色", "S", new BigDecimal("690.00"), sku1Img),
                        new CreateSkuItemRequest("IMG-OAT-M", "燕麥色", "M", new BigDecimal("690.00"), null)
                )
        ));
        assertThat(created.imageUrl()).isEqualTo(spuImg);
        SkuResponse sku1 = created.skus().stream().filter(s -> s.internalSkuCode().equals("IMG-BLK-S")).findFirst().orElseThrow();
        SkuResponse sku2 = created.skus().stream().filter(s -> s.internalSkuCode().equals("IMG-OAT-M")).findFirst().orElseThrow();
        assertThat(sku1.imageUrl()).isEqualTo(sku1Img);
        assertThat(sku2.imageUrl()).isNull();

        // 3. Add SKU3 with sku3Img via addSkusToSpu
        List<SkuResponse> added = spuService.addSkusToSpu(created.id(), new AddSkusToSpuRequest(
                List.of(new CreateSkuItemRequest("IMG-WHT-L", "白色", "L", new BigDecimal("720.00"), sku3Img))
        ));
        assertThat(added).hasSize(1);
        assertThat(added.get(0).imageUrl()).isEqualTo(sku3Img);

        // 4. Verify COALESCE fallback on GET /api/v1/skus/lookup
        List<SkuLookupItem> lookupItems = spuService.lookupSkus("SPU-IMG-001", null, 20);
        assertThat(lookupItems).hasSize(3);
        assertThat(lookupItems).filteredOn(i -> i.internalSkuCode().equals("IMG-BLK-S"))
                .singleElement().extracting(SkuLookupItem::imageUrl).isEqualTo(sku1Img);
        assertThat(lookupItems).filteredOn(i -> i.internalSkuCode().equals("IMG-OAT-M"))
                .singleElement().extracting(SkuLookupItem::imageUrl).isEqualTo(spuImg);
        assertThat(lookupItems).filteredOn(i -> i.internalSkuCode().equals("IMG-WHT-L"))
                .singleElement().extracting(SkuLookupItem::imageUrl).isEqualTo(sku3Img);

        // 5. Verify COALESCE fallback on GET /api/v1/inventories
        PageResponse<InventoryOverviewItem> inventories = inventoryQueryService.listInventories("SPU-IMG-001", null, null, 1, 20);
        assertThat(inventories.items()).hasSize(3);
        assertThat(inventories.items()).filteredOn(i -> i.internalSkuCode().equals("IMG-BLK-S"))
                .singleElement().extracting(InventoryOverviewItem::imageUrl).isEqualTo(sku1Img);
        assertThat(inventories.items()).filteredOn(i -> i.internalSkuCode().equals("IMG-OAT-M"))
                .singleElement().extracting(InventoryOverviewItem::imageUrl).isEqualTo(spuImg);

        // 6. Update SPU imageUrl -> SKU2 fallback reflects new SPU imageUrl
        SpuResponse updatedSpu = spuService.updateSpu(created.id(), new UpdateSpuRequest(
                "針織開襟衫（新版）", "上衣", "更新主圖", spuUpdatedImg, true
        ));
        assertThat(updatedSpu.imageUrl()).isEqualTo(spuUpdatedImg);
        List<SkuLookupItem> lookupAfterSpuUpdate = spuService.lookupSkus("IMG-OAT-M", null, 10);
        assertThat(lookupAfterSpuUpdate).singleElement().extracting(SkuLookupItem::imageUrl).isEqualTo(spuUpdatedImg);

        // 7. PATCH /api/v1/skus/{skuId}/image via MockMvc: reject illegal URL (400), set valid URL (200), clear to null (200)
        mockMvc.perform(patch("/api/v1/skus/{skuId}/image", sku2.id())
                        .header(HttpHeaders.AUTHORIZATION, authHeader)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"imageUrl\":\"https://evil.com/x.png\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("INVALID_IMAGE_URL"));

        mockMvc.perform(patch("/api/v1/skus/{skuId}/image", sku2.id())
                        .header(HttpHeaders.AUTHORIZATION, authHeader)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"imageUrl\":\"" + sku2NewImg + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.id").value(sku2.id()))
                .andExpect(jsonPath("$.data.imageUrl").value(sku2NewImg));

        // Now SKU2 overrides SPU image in inventories & lookup
        PageResponse<InventoryOverviewItem> invAfterSkuPatch = inventoryQueryService.listInventories("IMG-OAT-M", null, null, 1, 10);
        assertThat(invAfterSkuPatch.items()).singleElement().extracting(InventoryOverviewItem::imageUrl).isEqualTo(sku2NewImg);

        // Clear SKU2 image to null -> falls back to SPU image again
        mockMvc.perform(patch("/api/v1/skus/{skuId}/image", sku2.id())
                        .header(HttpHeaders.AUTHORIZATION, authHeader)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"imageUrl\":null}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.imageUrl").isEmpty());

        PageResponse<InventoryOverviewItem> invAfterSkuClear = inventoryQueryService.listInventories("IMG-OAT-M", null, null, 1, 10);
        assertThat(invAfterSkuClear.items()).singleElement().extracting(InventoryOverviewItem::imageUrl).isEqualTo(spuUpdatedImg);

        // Also test service-level UpdateSkuImageRequest directly
        SkuResponse clearedAgain = spuService.updateSkuImage(sku2.id(), new UpdateSkuImageRequest(null));
        assertThat(clearedAgain.imageUrl()).isNull();
    }

    private String extractImageUrl(MvcResult result) throws Exception {
        JsonNode root = objectMapper.readTree(result.getResponse().getContentAsString(StandardCharsets.UTF_8));
        return root.path("data").path("imageUrl").asText();
    }

    private void trackForCleanup(String imageUrl) {
        String filename = imageUrl.substring("/uploads/products/".length());
        Path filePath = Paths.get(uploadDir).toAbsolutePath().normalize().resolve("products").resolve(filename);
        assertThat(Files.exists(filePath)).isTrue();
        uploadedFilesToCleanup.add(filePath);
    }
}

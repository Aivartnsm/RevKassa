package ee.revkassa.controller.product;

import ee.revkassa.persistence.member.MemberRoleEnum;
import ee.revkassa.persistence.product.Product;
import ee.revkassa.testdata.TestData;
import ee.revkassa.testdata.TestSessions;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockMultipartHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.util.zip.CRC32;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * B42: product pictures. The server keeps only a shrunk copy; changing it does not change the product's version.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@Import({TestData.class, TestSessions.class})
class ProductImageFlowTest {

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private TestData testData;
    @Autowired
    private TestSessions testSessions;
    @Autowired
    private EntityManager entityManager;

    private MockHttpSession adminSession;
    private Product product;

    @BeforeEach
    void setUp() throws Exception {
        adminSession = testSessions.adminSession();
        product = testData.product("Pildiga õlu", 250, 5, true);
    }

    @Test
    void upload_bigPhoto_isShrunkToFitAndServedToMembers() throws Exception {
        upload(adminSession, picture(1000, 500, false, "jpeg"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.imageVersion").value(1))
                .andExpect(jsonPath("$.version").value(0));
        forget();

        MockHttpServletResponse response = mockMvc.perform(get(imageUrl()).session(testSessions.pinSession(MemberRoleEnum.MEMBER)))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.CONTENT_TYPE, "image/jpeg"))
                .andReturn().getResponse();
        BufferedImage served = ImageIO.read(new ByteArrayInputStream(response.getContentAsByteArray()));
        assertThat(served.getWidth()).isEqualTo(480);
        assertThat(served.getHeight()).isEqualTo(240);
        assertThat(response.getHeader(HttpHeaders.CACHE_CONTROL)).contains("private").contains("max-age=2592000");
        assertThat(response.getHeader(HttpHeaders.ETAG)).isNotBlank();
    }

    @Test
    void get_sameETag_returns304() throws Exception {
        upload(adminSession, picture(300, 300, false, "png")).andExpect(status().isOk());
        forget();
        String eTag = mockMvc.perform(get(imageUrl()).session(testSessions.memberSession()))
                .andReturn().getResponse().getHeader(HttpHeaders.ETAG);

        mockMvc.perform(get(imageUrl()).session(testSessions.memberSession()).header(HttpHeaders.IF_NONE_MATCH, eTag))
                .andExpect(status().isNotModified());
    }

    // The picture is a 200×800 green half with an empty right half: the empty half is cut off (B49)
    @Test
    void upload_transparentPicture_staysPng_andLosesItsEmptyEdge() throws Exception {
        upload(adminSession, picture(400, 800, true, "png")).andExpect(status().isOk());
        forget();

        MockHttpServletResponse response = mockMvc.perform(get(imageUrl()).session(testSessions.memberSession()))
                .andExpect(header().string(HttpHeaders.CONTENT_TYPE, "image/png"))
                .andReturn().getResponse();
        BufferedImage served = ImageIO.read(new ByteArrayInputStream(response.getContentAsByteArray()));
        assertThat(served.getHeight()).isEqualTo(480);
        assertThat(served.getWidth()).isEqualTo(120);
        assertThat(served.getColorModel().hasAlpha()).isTrue();
    }

    @Test
    void upload_webp_isAccepted() throws Exception {
        byte[] webp = ProductImageFlowTest.class.getResourceAsStream("/images/bottle-with-margins.webp").readAllBytes();

        upload(adminSession, webp).andExpect(status().isOk());
        forget();

        byte[] served = mockMvc.perform(get(imageUrl()).session(testSessions.memberSession()))
                .andExpect(header().string(HttpHeaders.CONTENT_TYPE, "image/png"))
                .andReturn().getResponse().getContentAsByteArray();
        assertThat(ImageIO.read(new ByteArrayInputStream(served)).getHeight()).isEqualTo(100);
    }

    @Test
    void upload_smallPicture_isNotEnlarged() throws Exception {
        upload(adminSession, picture(100, 80, false, "jpeg")).andExpect(status().isOk());
        forget();

        byte[] served = mockMvc.perform(get(imageUrl()).session(testSessions.memberSession()))
                .andReturn().getResponse().getContentAsByteArray();
        assertThat(ImageIO.read(new ByteArrayInputStream(served)).getWidth()).isEqualTo(100);
    }

    @Test
    void secondUpload_raisesImageVersion_andOpenProductFormCanStillSave() throws Exception {
        upload(adminSession, picture(300, 300, false, "jpeg")).andExpect(status().isOk());
        forget();
        upload(adminSession, picture(300, 300, false, "png")).andExpect(jsonPath("$.imageVersion").value(2));
        forget();

        mockMvc.perform(put("/api/admin/products/" + product.getId()).with(csrf()).session(adminSession)
                        .contentType(MediaType.APPLICATION_JSON).content("""
                                {"name":"Pildiga õlu","priceCents":300,"lowStockThreshold":6,"sortOrder":5,"active":true,"version":0}"""))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.imageVersion").value(2));
    }

    @Test
    void memberList_carriesImageVersion() throws Exception {
        upload(adminSession, picture(300, 300, false, "jpeg")).andExpect(status().isOk());
        forget();

        mockMvc.perform(get("/api/products").session(testSessions.memberSession()))
                .andExpect(jsonPath("$[?(@.id == " + product.getId() + ")].imageVersion").value(1));
    }

    @Test
    void upload_notAPicture_returns400WithCode159() throws Exception {
        upload(adminSession, "tere".getBytes())
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorCode").value(159));
        upload(adminSession, new byte[0])
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorCode").value(159));
    }

    // A small file that claims to be 20000x20000 pixels is refused before its pixels are decoded
    @Test
    void upload_hugeDimensions_returns400WithCode159() throws Exception {
        upload(adminSession, withPngSize(picture(10, 10, false, "png"), 20_000, 20_000))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorCode").value(159));
    }

    @Test
    void upload_withoutFilePart_returns400() throws Exception {
        mockMvc.perform(multipart(org.springframework.http.HttpMethod.PUT, imageUrlAdmin()).with(csrf()).session(adminSession))
                .andExpect(status().isBadRequest());
    }

    @Test
    void delete_removesPicture() throws Exception {
        upload(adminSession, picture(300, 300, false, "jpeg")).andExpect(status().isOk());
        forget();

        mockMvc.perform(delete(imageUrlAdmin()).with(csrf()).session(adminSession))
                .andExpect(status().isNoContent());
        forget();

        mockMvc.perform(get(imageUrl()).session(testSessions.memberSession()))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/admin/products").session(adminSession))
                .andExpect(jsonPath("$[?(@.id == " + product.getId() + ")].imageVersion").value((Object) null));
    }

    @Test
    void get_productWithoutPicture_returns404() throws Exception {
        mockMvc.perform(get(imageUrl()).session(testSessions.memberSession()))
                .andExpect(status().isNotFound());
    }

    @Test
    void upload_unknownProduct_returns404() throws Exception {
        mockMvc.perform(multipartPut("/api/admin/products/" + Long.MAX_VALUE + "/image", picture(10, 10, false, "png"))
                        .session(adminSession))
                .andExpect(status().isNotFound());
    }

    @Test
    void upload_byMemberOrPinAdmin_returns403() throws Exception {
        for (MockHttpSession session : new MockHttpSession[]{testSessions.memberSession(), testSessions.pinSession(MemberRoleEnum.ADMIN)}) {
            upload(session, picture(10, 10, false, "png")).andExpect(status().isForbidden());
            mockMvc.perform(delete(imageUrlAdmin()).with(csrf()).session(session)).andExpect(status().isForbidden());
        }
    }

    @Test
    void get_withoutSession_returns401() throws Exception {
        mockMvc.perform(get(imageUrl())).andExpect(status().isUnauthorized());
    }

    // ---- helpers ----

    private ResultActions upload(MockHttpSession session, byte[] file) throws Exception {
        return mockMvc.perform(multipartPut(imageUrlAdmin(), file).session(session));
    }

    private MockMultipartHttpServletRequestBuilder multipartPut(String url, byte[] file) {
        MockMultipartHttpServletRequestBuilder builder = multipart(org.springframework.http.HttpMethod.PUT, url);
        builder.file(new MockMultipartFile("file", "pilt", "application/octet-stream", file));
        builder.with(csrf());
        return builder;
    }

    private String imageUrl() {
        return "/api/products/" + product.getId() + "/image";
    }

    private String imageUrlAdmin() {
        return "/api/admin/products/" + product.getId() + "/image";
    }

    private static byte[] picture(int width, int height, boolean transparent, String format) throws IOException {
        BufferedImage image = new BufferedImage(width, height, transparent ? BufferedImage.TYPE_INT_ARGB : BufferedImage.TYPE_INT_RGB);
        Graphics2D graphics = image.createGraphics();
        graphics.setColor(new Color(15, 122, 62, transparent ? 128 : 255));
        graphics.fillRect(0, 0, width / 2, height);
        graphics.dispose();
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        ImageIO.write(image, format, output);
        return output.toByteArray();
    }

    // Writes a new width and height into the PNG header (IHDR) with a matching checksum
    private static byte[] withPngSize(byte[] png, int width, int height) {
        ByteBuffer buffer = ByteBuffer.wrap(png);
        buffer.putInt(16, width);
        buffer.putInt(20, height);
        CRC32 crc = new CRC32();
        crc.update(png, 12, 17);
        buffer.putInt(29, (int) crc.getValue());
        return png;
    }

    // All requests share the test transaction: write and forget, as a commit would between real requests
    private void forget() {
        entityManager.flush();
        entityManager.clear();
    }
}

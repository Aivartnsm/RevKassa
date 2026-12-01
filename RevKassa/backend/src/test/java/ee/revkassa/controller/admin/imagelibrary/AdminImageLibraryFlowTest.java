package ee.revkassa.controller.admin.imagelibrary;

import com.jayway.jsonpath.JsonPath;
import ee.revkassa.persistence.auditlog.AuditActionEnum;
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
import org.springframework.mock.web.MockHttpSession;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * B50: the image library — upload (named after the file), search ignoring case and accents, rename, delete, and
 * copying a picture to a product, which then keeps it whatever happens in the library.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@Import({TestData.class, TestSessions.class})
class AdminImageLibraryFlowTest {

    private static final String LIBRARY = "/api/admin/image-library";

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private TestData testData;
    @Autowired
    private TestSessions testSessions;
    @Autowired
    private EntityManager entityManager;

    private MockHttpSession adminSession;

    @BeforeEach
    void setUp() throws Exception {
        adminSession = testSessions.adminSession();
    }

    @Test
    void upload_takesItsNameFromTheFile_andIsTrimmedWithAThumbnail() throws Exception {
        Long imageId = add("double-bock-05l_sml.png.webp", bottle(600, 1000))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.name").value("Double Bock 05l Sml"))
                .andReturn().getResponse().getContentAsString().transform(AdminImageLibraryFlowTest::idOf);

        BufferedImage picture = served(LIBRARY + "/" + imageId + "/image");
        BufferedImage thumbnail = served(LIBRARY + "/" + imageId + "/thumbnail");
        // The bottle is a 120×1000 strip of the canvas: trimmed, then 480 tall
        assertThat(picture.getHeight()).isEqualTo(480);
        assertThat(picture.getWidth()).isEqualTo(58);
        assertThat(thumbnail.getHeight()).isEqualTo(160);
    }

    @Test
    void upload_withAName_keepsIt() throws Exception {
        add("x.png", "Põhjala Öö", bottle(100, 200)).andExpect(jsonPath("$.name").value("Põhjala Öö"));
    }

    @Test
    void search_ignoresCaseAccentsAndPunctuation() throws Exception {
        add("x.png", "Jõuluporter " + suffix(), bottle(50, 100));
        add("x.png", "A. Le Coq Porter " + suffix(), bottle(50, 100));
        add("x.png", "Saku Kuld " + suffix(), bottle(50, 100));

        search("JOULU").andExpect(jsonPath("$.images[?(@.name =~ /Jõuluporter.*/)]", hasSize(1)));
        search("le coq").andExpect(jsonPath("$.images[?(@.name =~ /A. Le Coq Porter.*/)]", hasSize(1)));
        search("coq porter " + suffix()).andExpect(jsonPath("$.images", hasSize(1)));
        search("porter " + suffix()).andExpect(jsonPath("$.images", hasSize(2)));
        search("saku kuld " + suffix()).andExpect(jsonPath("$.images", hasSize(1)));
    }

    @Test
    void rename_changesNameAndSearch() throws Exception {
        Long imageId = idOf(add("x.png", "Vana " + suffix(), bottle(50, 100)).andReturn().getResponse().getContentAsString());

        mockMvc.perform(put(LIBRARY + "/" + imageId).with(csrf()).session(adminSession)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"Õllenaut " + suffix() + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Õllenaut " + suffix()));

        search("ollenaut " + suffix()).andExpect(jsonPath("$.images", hasSize(1)));
        search("vana " + suffix()).andExpect(jsonPath("$.images", hasSize(0)));
    }

    @Test
    void copyToProduct_givesTheProductItsOwnCopy_thatSurvivesDeletingFromTheLibrary() throws Exception {
        Product product = testData.product("Kogu Lager", 250, 900, true);
        Long imageId = idOf(add("x.png", "Kogu Lager pilt", bottle(100, 200)).andReturn().getResponse().getContentAsString());

        mockMvc.perform(put("/api/admin/products/" + product.getId() + "/image/from-library/" + imageId)
                        .with(csrf()).session(adminSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.imageVersion").value(1));
        mockMvc.perform(delete(LIBRARY + "/" + imageId).with(csrf()).session(adminSession))
                .andExpect(status().isNoContent());
        entityManager.flush();
        entityManager.clear();

        mockMvc.perform(get(LIBRARY + "/" + imageId + "/image").session(adminSession)).andExpect(status().isNotFound());
        assertThat(served("/api/products/" + product.getId() + "/image").getHeight()).isEqualTo(200);
        String details = entityManager.createQuery("select a.details from AuditLog a where a.targetId = :id and a.action = :action",
                        String.class)
                .setParameter("id", product.getId()).setParameter("action", AuditActionEnum.PRODUCT_IMAGE_SAVED)
                .getSingleResult();
        assertThat(details).isEqualTo("kogust: Kogu Lager pilt");
    }

    @Test
    void copyToProduct_unknownPicture_returns404() throws Exception {
        Product product = testData.product("Kogu Lager", 250, 900, true);

        mockMvc.perform(put("/api/admin/products/" + product.getId() + "/image/from-library/" + Long.MAX_VALUE)
                        .with(csrf()).session(adminSession))
                .andExpect(status().isNotFound());
    }

    @Test
    void upload_notAPicture_returns400With159() throws Exception {
        add("x.png", "not a picture".getBytes())
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorCode").value(159));
    }

    @Test
    void picture_isCachedForLong() throws Exception {
        Long imageId = idOf(add("x.png", bottle(50, 100)).andReturn().getResponse().getContentAsString());

        String cacheControl = mockMvc.perform(get(LIBRARY + "/" + imageId + "/thumbnail").session(adminSession))
                .andReturn().getResponse().getHeader(HttpHeaders.CACHE_CONTROL);
        assertThat(cacheControl).contains("immutable").contains("private");
    }

    @Test
    void library_byMemberOrAdminWithPin_returns403() throws Exception {
        mockMvc.perform(get(LIBRARY).session(testSessions.memberSession())).andExpect(status().isForbidden());
        mockMvc.perform(get(LIBRARY).session(testSessions.pinSession(MemberRoleEnum.ADMIN))).andExpect(status().isForbidden());
    }

    // ---- helpers ----

    private ResultActions add(String fileName, byte[] file) throws Exception {
        return mockMvc.perform(multipart(LIBRARY).file(new MockMultipartFile("file", fileName, "image/png", file))
                .with(csrf()).session(adminSession));
    }

    private ResultActions add(String fileName, String name, byte[] file) throws Exception {
        return mockMvc.perform(multipart(LIBRARY)
                .file(new MockMultipartFile("file", fileName, "image/png", file))
                .file(new MockMultipartFile("name", "", "text/plain", name.getBytes(java.nio.charset.StandardCharsets.UTF_8)))
                .with(csrf()).session(adminSession));
    }

    private ResultActions search(String text) throws Exception {
        return mockMvc.perform(get(LIBRARY).param("search", text).session(adminSession)).andExpect(status().isOk());
    }

    private BufferedImage served(String url) throws Exception {
        byte[] body = mockMvc.perform(get(url).session(adminSession)).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsByteArray();
        return ImageIO.read(new ByteArrayInputStream(body));
    }

    // A transparent canvas with a bottle in its middle third, top to bottom
    private static byte[] bottle(int width, int height) throws IOException {
        BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
        Graphics2D graphics = image.createGraphics();
        graphics.setColor(new Color(90, 60, 20));
        graphics.fillRect(width / 3, 0, width / 5, height);
        graphics.dispose();
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        ImageIO.write(image, "png", output);
        return output.toByteArray();
    }

    // Names unique to this test, so pictures left in the shared database by others never match
    private String suffix() {
        return "t" + Integer.toHexString(System.identityHashCode(this));
    }

    private static Long idOf(String body) {
        return ((Number) JsonPath.read(body, "$.imageId")).longValue();
    }
}

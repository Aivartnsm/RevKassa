package ee.revkassa.service;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class ImageLibraryServiceTest {

    @Test
    void searchText_isLowerCaseWithoutAccentsOrPunctuation() {
        assertThat(ImageLibraryService.toSearchText("Põhjala Öö!")).isEqualTo("pohjala oo");
        assertThat(ImageLibraryService.toSearchText("A. Le Coq  Porter")).isEqualTo("a le coq porter");
        assertThat(ImageLibraryService.toSearchText("Valmiermuiža Šerriporter Ümar Äädik")).isEqualTo("valmiermuiza serriporter umar aadik");
        assertThat(ImageLibraryService.toSearchText(null)).isEmpty();
    }

    @Test
    void nameFromFileName_dropsExtensionsAndSeparators() {
        assertThat(ImageLibraryService.nameFromFileName("double-bock.png")).isEqualTo("Double Bock");
        assertThat(ImageLibraryService.nameFromFileName("pilsner-05l-pudel_variatsiooniks.png.webp")).isEqualTo("Pilsner 05l Pudel Variatsiooniks");
        assertThat(ImageLibraryService.nameFromFileName("C:\\fakepath\\saare-taar.JPG")).isEqualTo("Saare Taar");
        assertThat(ImageLibraryService.nameFromFileName(".png")).isEqualTo("Pilt");
        assertThat(ImageLibraryService.nameFromFileName(null)).isEqualTo("Pilt");
    }
}

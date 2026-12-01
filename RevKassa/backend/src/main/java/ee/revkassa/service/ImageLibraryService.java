package ee.revkassa.service;

import ee.revkassa.controller.admin.imagelibrary.dto.LibraryImageDto;
import ee.revkassa.controller.admin.imagelibrary.dto.LibraryImagePageDto;
import ee.revkassa.infrastructure.error.Error;
import ee.revkassa.infrastructure.exception.BadRequestException;
import ee.revkassa.infrastructure.exception.PrimaryKeyNotFoundException;
import ee.revkassa.infrastructure.image.ImageResizer;
import ee.revkassa.infrastructure.image.ImageResizer.ResizedImage;
import ee.revkassa.persistence.auditlog.AuditActionEnum;
import ee.revkassa.persistence.auditlog.AuditTargetTypeEnum;
import ee.revkassa.persistence.libraryimage.LibraryImage;
import ee.revkassa.persistence.libraryimage.LibraryImageRepository;
import ee.revkassa.persistence.libraryimage.LibraryImageSummary;
import ee.revkassa.persistence.member.MemberRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Slice;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.text.Normalizer;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.Arrays;
import java.util.Locale;
import java.util.stream.Collectors;

/**
 * The image library: cut-out product pictures, prepared once like a product's picture (B49), that the admin picks
 * for a product. Choosing copies the picture to the product (ProductImageService), so nothing here changes a product.
 * Search ignores case, accents and punctuation, and finds the words in order with anything between them: "joulu"
 * finds "Jõuluporter", "coq porter" finds "A. Le Coq Porter".
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ImageLibraryService {

    public static final int PAGE_SIZE = 48;
    public static final int THUMBNAIL_SIDE = 160;
    public static final int MAX_NAME_LENGTH = 100;
    private static final String DEFAULT_NAME = "Pilt";

    private final LibraryImageRepository libraryImageRepository;
    private final MemberRepository memberRepository;
    private final AuditLogService auditLogService;
    private final Clock clock;

    @Transactional(readOnly = true)
    public LibraryImagePageDto getImages(String search, int page) {
        String searchText = toSearchText(search);
        // The words in this order, anything between them: "coq porter" finds "A. Le Coq Porter"
        String pattern = "%" + searchText.replace(' ', '%') + "%";
        Slice<LibraryImageSummary> images = libraryImageRepository.findByName(!searchText.isEmpty(), pattern,
                PageRequest.of(page, PAGE_SIZE));
        return new LibraryImagePageDto(images.getContent().stream().map(ImageLibraryService::toLibraryImageDto).toList(),
                page, images.hasNext());
    }

    /**
     * @param fileName the uploaded file's name, the picture's name when none is given ("double-bock.png" → "Double Bock")
     */
    @Transactional
    public LibraryImageDto addImage(byte[] upload, String fileName, String name, Long adminId) {
        if (upload == null || upload.length == 0) {
            throw new BadRequestException(Error.IMAGE_INVALID);
        }
        ResizedImage picture = ImageResizer.resize(upload, ProductImageService.MAX_SIDE);
        ResizedImage thumbnail = ImageResizer.resize(picture.data(), THUMBNAIL_SIDE);
        LibraryImage image = new LibraryImage();
        setName(image, name == null || name.isBlank() ? nameFromFileName(fileName) : name);
        image.setContentType(picture.contentType());
        image.setImageData(picture.data());
        image.setThumbnailData(thumbnail.data());
        image.setCreatedBy(memberRepository.getReferenceById(adminId));
        image.setCreatedAt(OffsetDateTime.now(clock));
        libraryImageRepository.save(image);
        recordInAuditLog(AuditActionEnum.LIBRARY_IMAGE_ADDED, image, adminId, null);
        log.info("Library image added: imageId={}, bytes={}, adminId={}", image.getId(), picture.data().length, adminId);
        return toLibraryImageDto(image);
    }

    @Transactional
    public LibraryImageDto renameImage(Long imageId, String name, Long adminId) {
        LibraryImage image = getValidImageBy(imageId);
        String oldName = image.getName();
        setName(image, name);
        recordInAuditLog(AuditActionEnum.LIBRARY_IMAGE_RENAMED, image, adminId,
                new AuditDetails().change("nimi", oldName, image.getName()).build());
        return toLibraryImageDto(image);
    }

    // Products that use the picture keep their own copy
    @Transactional
    public void deleteImage(Long imageId, Long adminId) {
        LibraryImage image = getValidImageBy(imageId);
        libraryImageRepository.delete(image);
        recordInAuditLog(AuditActionEnum.LIBRARY_IMAGE_DELETED, image, adminId, null);
        log.info("Library image deleted: imageId={}, adminId={}", imageId, adminId);
    }

    @Transactional(readOnly = true)
    public LibraryImage getImage(Long imageId) {
        return getValidImageBy(imageId);
    }

    /**
     * "Põhjala Öö!" → "pohjala oo": lower case, accents dropped (õ, ä, ö, ü, š, ž too), every run of other
     * characters one space.
     */
    static String toSearchText(String text) {
        if (text == null) {
            return "";
        }
        String withoutAccents = Normalizer.normalize(text.toLowerCase(Locale.ROOT), Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "");
        return withoutAccents.replaceAll("[^a-z0-9]+", " ").strip();
    }

    // "pilsner-05l_pudel.png.webp" → "Pilsner 05l Pudel"
    static String nameFromFileName(String fileName) {
        if (fileName == null) {
            return DEFAULT_NAME;
        }
        String base = fileName.replaceAll(".*[/\\\\]", "").replaceAll("(?i)(\\.(png|webp|jpe?g|gif))+$", "");
        String words = Arrays.stream(base.split("[-_\\s]+"))
                .filter(word -> !word.isBlank())
                .map(word -> word.substring(0, 1).toUpperCase(Locale.ROOT) + word.substring(1))
                .collect(Collectors.joining(" "));
        return words.isBlank() ? DEFAULT_NAME : words;
    }

    private LibraryImage getValidImageBy(Long imageId) {
        return libraryImageRepository.findById(imageId)
                .orElseThrow(() -> new PrimaryKeyNotFoundException(Error.ENTRY_NOT_FOUND));
    }

    private static void setName(LibraryImage image, String name) {
        String stripped = name.strip();
        String cut = stripped.length() > MAX_NAME_LENGTH ? stripped.substring(0, MAX_NAME_LENGTH).strip() : stripped;
        image.setName(cut);
        image.setSearchName(toSearchText(cut));
    }

    private void recordInAuditLog(AuditActionEnum action, LibraryImage image, Long adminId, String details) {
        auditLogService.record(adminId, AuditEntry.of(action)
                .target(AuditTargetTypeEnum.LIBRARY_IMAGE, image.getId(), image.getName())
                .details(details));
    }

    private static LibraryImageDto toLibraryImageDto(LibraryImageSummary summary) {
        return new LibraryImageDto(summary.id(), summary.name());
    }

    private static LibraryImageDto toLibraryImageDto(LibraryImage image) {
        return new LibraryImageDto(image.getId(), image.getName());
    }
}

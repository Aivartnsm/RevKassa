package ee.revkassa.service;

import ee.revkassa.controller.me.dto.FavouritesDto;
import ee.revkassa.controller.me.dto.FavouritesUpdateRequestDto;
import ee.revkassa.infrastructure.error.Error;
import ee.revkassa.infrastructure.exception.BadRequestException;
import ee.revkassa.infrastructure.exception.PrimaryKeyNotFoundException;
import ee.revkassa.persistence.city.City;
import ee.revkassa.persistence.member.Member;
import ee.revkassa.persistence.member.MemberRepository;
import ee.revkassa.persistence.memberfavourite.MemberFavourite;
import ee.revkassa.persistence.memberfavourite.MemberFavouriteRepository;
import ee.revkassa.persistence.product.ProductRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * A member's starred products in their own order, a separate list in every city: saving replaces only the list of the
 * city the member is in. Positions are unique within the member, so a city's list goes after those of the others.
 * Hidden products stay in the list (the buying view leaves them out) and come back if the product is shown again.
 */
@Service
@RequiredArgsConstructor
public class FavouriteService {

    private final MemberFavouriteRepository memberFavouriteRepository;
    private final MemberRepository memberRepository;
    private final ProductRepository productRepository;
    private final CityResolver cityResolver;
    private final Clock clock;

    @Transactional(readOnly = true)
    public FavouritesDto getFavourites(Long memberId, String deviceToken, Long cityId) {
        City city = cityResolver.getMemberCity(getValidMemberBy(memberId), deviceToken, cityId);
        return findFavourites(memberId, city);
    }

    @Transactional
    public FavouritesDto replaceFavourites(Long memberId, String deviceToken, Long cityId,
                                           FavouritesUpdateRequestDto request) {
        List<Long> productIds = request.getProductIds();
        Member member = getValidMemberForUpdateBy(memberId);
        City city = cityResolver.getMemberCity(member, deviceToken, cityId);
        validateProductsExist(productIds, city);
        memberFavouriteRepository.deleteByMemberIdInCity(memberId, city.getId());
        int firstPosition = memberFavouriteRepository.findLastPosition(memberId) + 1;
        memberFavouriteRepository.saveAll(createFavourites(member, productIds, firstPosition));
        return findFavourites(memberId, city);
    }

    private Member getValidMemberBy(Long memberId) {
        return memberRepository.findById(memberId)
                .orElseThrow(() -> new PrimaryKeyNotFoundException(Error.ENTRY_NOT_FOUND));
    }

    private FavouritesDto findFavourites(Long memberId, City city) {
        return new FavouritesDto(memberFavouriteRepository.findProductIds(memberId, city.getId()));
    }

    // Two saves from two devices run one after another instead of colliding on the same positions
    private Member getValidMemberForUpdateBy(Long memberId) {
        return memberRepository.findForUpdate(memberId)
                .orElseThrow(() -> new PrimaryKeyNotFoundException(Error.ENTRY_NOT_FOUND));
    }

    private void validateProductsExist(List<Long> productIds, City city) {
        if (!productIds.isEmpty() && productRepository.countByIdsInCity(productIds, city.getId()) != productIds.size()) {
            throw new BadRequestException(Error.UNKNOWN_PRODUCT);
        }
    }

    private List<MemberFavourite> createFavourites(Member member, List<Long> productIds, int firstPosition) {
        OffsetDateTime now = OffsetDateTime.now(clock);
        List<MemberFavourite> favourites = new ArrayList<>();
        for (int i = 0; i < productIds.size(); i++) {
            favourites.add(createFavourite(member, productIds.get(i), firstPosition + i, now));
        }
        return favourites;
    }

    private MemberFavourite createFavourite(Member member, Long productId, int position, OffsetDateTime now) {
        MemberFavourite favourite = new MemberFavourite();
        favourite.setMember(member);
        favourite.setProduct(productRepository.getReferenceById(productId));
        favourite.setPosition(position);
        favourite.setCreatedAt(now);
        return favourite;
    }
}

package ee.revkassa.service;

import ee.revkassa.controller.admin.member.dto.MemberCreateRequestDto;
import ee.revkassa.controller.admin.sheetimport.dto.SheetMemberChoiceDto;
import ee.revkassa.infrastructure.error.Error;
import ee.revkassa.infrastructure.exception.BadRequestException;
import ee.revkassa.infrastructure.exception.ForbiddenException;
import ee.revkassa.persistence.city.City;
import ee.revkassa.persistence.city.CityRepository;
import ee.revkassa.persistence.member.Member;
import ee.revkassa.persistence.member.MemberRepository;
import ee.revkassa.persistence.membershiplevel.MembershipLevel;
import ee.revkassa.persistence.membershiplevel.MembershipLevelRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.Function;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * Decides who gets the sheet's rows: an account with the same register name or email, otherwise a new member. Imported
 * are the people with rows and those in either unit now. All rows of one person go to one city, so their balance there
 * is the sheet's. Nothing is saved here.
 */
@Component
@RequiredArgsConstructor
public class SheetImportPlanner {

    private static final String DEFAULT_CITY = "Tartu";
    private static final String RESIGNED_STATUS = "er";
    private static final String DISCIPLINED_STATUS = "juhtser";
    private static final Pattern EMAIL = Pattern.compile("[^\\s@,;<>]+@[^\\s@,;<>]+\\.[^\\s@,;<>]+");

    private final MemberRepository memberRepository;
    private final CityRepository cityRepository;
    private final MembershipLevelRepository membershipLevelRepository;
    private final CityResolver cityResolver;

    /**
     * @param choices what the admin changed or confirmed; people without a choice get the same as in the preview
     */
    public SheetImportPlan plan(SheetData sheet, List<SheetMemberChoiceDto> choices) {
        List<SheetProblem> problems = new ArrayList<>(sheet.problems());
        List<City> cities = cityRepository.findAllActive();
        City defaultCity = getDefaultCity(cities);
        Map<String, SheetPerson> people = findImportedPeople(sheet, problems);
        Map<String, SheetMemberChoiceDto> choicesByName = toChoicesByName(choices, people.keySet());
        Accounts accounts = new Accounts(memberRepository.findAllMembers());
        Map<String, String> emails = findUsableEmails(people.values(), problems);
        Map<String, Member> matches = matchAccounts(people, emails, choicesByName, accounts);
        Map<String, MembershipLevel> levels = membershipLevelRepository.findAllLevels().stream()
                .collect(Collectors.toMap(level -> SheetData.keyOf(level.getName()), Function.identity()));
        Map<String, Map<City, Long>> paidByCity = sumPaidByCity(sheet.receipts(), cities);
        Map<String, String> names = findNames(sheet);

        List<SheetMember> members = new ArrayList<>();
        people.forEach((key, person) -> {
            SheetMemberChoiceDto choice = choicesByName.get(key);
            CityChoice city = choice == null ? guessCity(person, paidByCity.getOrDefault(key, Map.of()), cities, defaultCity)
                    : new CityChoice(cityResolver.getValidActiveCityBy(choice.getCityId()), SheetCityReasonEnum.CHOSEN);
            Member account = matches.get(key);
            String name = person == null ? names.get(key) : person.name();
            members.add(new SheetMember(name, person, account, findFreeEmail(name, person, emails.get(key), account, accounts, problems),
                    findLevel(person, account, levels, problems), city.city(), city.reason()));
        });
        validateRegisterNamesFree(members, accounts);
        addRowProblems(sheet, problems);
        return new SheetImportPlan(members, problems, findPayerlessCities(sheet.receipts(), cities, defaultCity));
    }

    // ---- who ----

    // By name in alphabetical order; a null person = not in the register
    private static Map<String, SheetPerson> findImportedPeople(SheetData sheet, List<SheetProblem> problems) {
        Map<String, String> namesWithRows = findNames(sheet);
        Map<String, SheetPerson> people = new TreeMap<>();
        sheet.people().stream()
                .filter(person -> person.belongsToUnit() || namesWithRows.containsKey(SheetData.keyOf(person.name())))
                .forEach(person -> people.putIfAbsent(SheetData.keyOf(person.name()), person));
        namesWithRows.forEach((key, name) -> {
            if (!people.containsKey(key)) {
                people.put(key, null);
                problems.add(new SheetProblem(SheetProblemEnum.NOT_IN_REGISTER, null, null, name));
            }
        });
        return people;
    }

    private static Map<String, String> findNames(SheetData sheet) {
        Map<String, String> names = new LinkedHashMap<>();
        sheet.claims().forEach(claim -> names.putIfAbsent(SheetData.keyOf(claim.name()), claim.name()));
        sheet.receipts().stream().filter(receipt -> receipt.name() != null)
                .forEach(receipt -> names.putIfAbsent(SheetData.keyOf(receipt.name()), receipt.name()));
        return names;
    }

    private static Map<String, SheetMemberChoiceDto> toChoicesByName(List<SheetMemberChoiceDto> choices, Set<String> names) {
        Map<String, SheetMemberChoiceDto> byName = new HashMap<>();
        for (SheetMemberChoiceDto choice : choices) {
            String key = SheetData.keyOf(choice.getRegisterName());
            if (!names.contains(key) || byName.put(key, choice) != null) {
                throw new BadRequestException(Error.INVALID_REQUEST);
            }
        }
        return byName;
    }

    // ---- accounts and emails ----

    private static final class Accounts {

        private final Map<Long, Member> byId;
        private final Map<String, Member> byEmail;
        private final Map<String, Member> byRegisterName;

        private Accounts(List<Member> members) {
            byId = members.stream().collect(Collectors.toMap(Member::getId, Function.identity()));
            byEmail = members.stream().filter(member -> member.getEmail() != null)
                    .collect(Collectors.toMap(member -> SheetData.keyOf(member.getEmail()), Function.identity()));
            byRegisterName = members.stream().filter(member -> member.getRegisterName() != null)
                    .collect(Collectors.toMap(member -> SheetData.keyOf(member.getRegisterName()), Function.identity()));
        }
    }

    // By the person's name. Two people may not have the same email, and nobody can say whose it is
    private static Map<String, String> findUsableEmails(Collection<SheetPerson> people, List<SheetProblem> problems) {
        Map<String, Long> uses = people.stream().filter(person -> person != null && person.email() != null)
                .collect(Collectors.groupingBy(person -> SheetData.keyOf(person.email()), Collectors.counting()));
        Map<String, String> emails = new HashMap<>();
        for (SheetPerson person : people) {
            if (person != null) {
                Optional<SheetProblemEnum> problem = findEmailProblem(person.email(), uses);
                problem.ifPresentOrElse(kind -> problems.add(new SheetProblem(kind, SheetReader.PEOPLE, person.row(), person.name())),
                        () -> emails.put(SheetData.keyOf(person.name()), person.email()));
            }
        }
        return emails;
    }

    private static Optional<SheetProblemEnum> findEmailProblem(String email, Map<String, Long> uses) {
        if (email == null) {
            return Optional.of(SheetProblemEnum.EMAIL_MISSING);
        }
        if (email.length() > MemberCreateRequestDto.MAX_EMAIL_LENGTH || !EMAIL.matcher(email).matches()) {
            return Optional.of(SheetProblemEnum.EMAIL_UNREADABLE);
        }
        return uses.get(SheetData.keyOf(email)) > 1 ? Optional.of(SheetProblemEnum.EMAIL_SHARED) : Optional.empty();
    }

    // The admin's choice first; then the register name, which is unique; then the email
    private static Map<String, Member> matchAccounts(Map<String, SheetPerson> people, Map<String, String> emails,
                                                     Map<String, SheetMemberChoiceDto> choices, Accounts accounts) {
        Map<String, Member> matches = new HashMap<>();
        Set<Long> used = new HashSet<>();
        choices.forEach((key, choice) -> {
            if (choice.getMemberId() != null) {
                Member account = accounts.byId.get(choice.getMemberId());
                if (account == null || !used.add(account.getId())) {
                    throw new BadRequestException(Error.INVALID_REQUEST);
                }
                matches.put(key, account);
            }
        });
        List<String> unchosen = people.keySet().stream().filter(key -> !choices.containsKey(key)).toList();
        unchosen.forEach(key -> match(key, accounts.byRegisterName.get(key), matches, used));
        unchosen.stream().filter(key -> !matches.containsKey(key) && emails.containsKey(key))
                .forEach(key -> match(key, accounts.byEmail.get(SheetData.keyOf(emails.get(key))), matches, used));
        return matches;
    }

    private static void match(String key, Member account, Map<String, Member> matches, Set<Long> used) {
        if (account != null && used.add(account.getId())) {
            matches.put(key, account);
        }
    }

    // An account keeps the email it has
    private static String findFreeEmail(String name, SheetPerson person, String email, Member account, Accounts accounts,
                                        List<SheetProblem> problems) {
        if (account != null && account.getEmail() != null) {
            return account.getEmail();
        }
        if (email != null && accounts.byEmail.containsKey(SheetData.keyOf(email))) {
            problems.add(new SheetProblem(SheetProblemEnum.EMAIL_TAKEN, SheetReader.PEOPLE, person.row(), name));
            return null;
        }
        return email;
    }

    // The admin may say that an account with the same register name is somebody else: then that one must be renamed first
    private static void validateRegisterNamesFree(List<SheetMember> members, Accounts accounts) {
        Set<Long> matchedIds = members.stream().map(SheetMember::account).filter(Objects::nonNull).map(Member::getId).collect(Collectors.toSet());
        for (SheetMember member : members) {
            Member holder = accounts.byRegisterName.get(SheetData.keyOf(member.name()));
            if (holder != null && !matchedIds.contains(holder.getId())) {
                throw new ForbiddenException(Error.REGISTER_NAME_TAKEN);
            }
        }
    }

    // ---- level ----

    private MembershipLevel findLevel(SheetPerson person, Member account, Map<String, MembershipLevel> levels, List<SheetProblem> problems) {
        if (person == null) {
            return account == null ? getFirstActiveLevel() : account.getLevel();
        }
        String status = SheetData.keyOf(person.status());
        boolean isTemporary = status.equals(RESIGNED_STATUS) || status.equals(DISCIPLINED_STATUS);
        MembershipLevel level = levels.get(isTemporary ? SheetData.keyOf(person.baseStatus()) : status);
        if (level == null) {
            problems.add(new SheetProblem(SheetProblemEnum.LEVEL_UNKNOWN, SheetReader.PEOPLE, person.row(), person.name()));
            return getFirstActiveLevel();
        }
        return level;
    }

    // ---- city ----

    private record CityChoice(City city, SheetCityReasonEnum reason) {
    }

    // For rows that nothing else is known about
    City getDefaultCity(List<City> cities) {
        return findCity(DEFAULT_CITY, cities).orElseGet(cityResolver::getFirstActiveCity);
    }

    private static CityChoice guessCity(SheetPerson person, Map<City, Long> paid, List<City> cities, City defaultCity) {
        Optional<City> convent = person == null ? Optional.empty() : findCity(person.convent(), cities);
        if (convent.isPresent()) {
            return new CityChoice(convent.get(), SheetCityReasonEnum.CONVENT);
        }
        Optional<City> residence = person == null ? Optional.empty() : findCity(person.residence(), cities);
        if (residence.isPresent()) {
            return new CityChoice(residence.get(), SheetCityReasonEnum.RESIDENCE);
        }
        long mostPaid = paid.values().stream().mapToLong(Long::longValue).max().orElse(0);
        if (mostPaid <= 0) {
            return new CityChoice(defaultCity, SheetCityReasonEnum.DEFAULT);
        }
        List<City> mostPaidCities = cities.stream().filter(city -> paid.getOrDefault(city, 0L) == mostPaid).toList();
        return new CityChoice(mostPaidCities.contains(defaultCity) ? defaultCity : mostPaidCities.getFirst(), SheetCityReasonEnum.PAYMENTS);
    }

    // "Tartu konvent", "Tallinna konvent" and "Tartu" begin with the city's name
    static Optional<City> findCity(String text, List<City> cities) {
        String key = SheetData.keyOf(text);
        return cities.stream().filter(city -> key.startsWith(SheetData.keyOf(city.getName()))).findFirst();
    }

    // "Swed Tartu" and "Kuluaruanne Tartu" end with it
    static Optional<City> findSourceCity(String source, List<City> cities) {
        String key = SheetData.keyOf(source);
        return cities.stream().filter(city -> key.endsWith(" " + SheetData.keyOf(city.getName()))).findFirst();
    }

    private static Map<String, Map<City, Long>> sumPaidByCity(List<SheetReceipt> receipts, List<City> cities) {
        Map<String, Map<City, Long>> paid = new HashMap<>();
        for (SheetReceipt receipt : receipts) {
            findSourceCity(receipt.source(), cities).ifPresent(city -> paid.computeIfAbsent(SheetData.keyOf(receipt.name()), key -> new HashMap<>())
                    .merge(city, receipt.amountCents(), Long::sum));
        }
        return paid;
    }

    private static Map<Integer, City> findPayerlessCities(List<SheetReceipt> receipts, List<City> cities, City defaultCity) {
        return receipts.stream().filter(receipt -> receipt.name() == null)
                .collect(Collectors.toMap(SheetReceipt::row, receipt -> findSourceCity(receipt.source(), cities).orElse(defaultCity)));
    }

    // ---- rows ----

    private static void addRowProblems(SheetData sheet, List<SheetProblem> problems) {
        sheet.claims().stream().filter(claim -> claim.description() == null)
                .forEach(claim -> problems.add(new SheetProblem(SheetProblemEnum.DESCRIPTION_MISSING, SheetReader.CLAIMS, claim.row(), claim.name())));
        sheet.receipts().stream().filter(receipt -> receipt.name() == null)
                .forEach(receipt -> problems.add(new SheetProblem(SheetProblemEnum.PAYER_MISSING, SheetReader.RECEIPTS, receipt.row(), null)));
    }

    // MembershipLevelService keeps at least one level active
    private MembershipLevel getFirstActiveLevel() {
        return membershipLevelRepository.findAllActive().getFirst();
    }
}

package com.rallit.domain.user.entity;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.temporal.ChronoUnit;
import java.util.HashSet;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

import com.rallit.domain.region.entity.Area;
import com.rallit.domain.user.enums.AgeGroup;
import com.rallit.domain.user.enums.Gender;
import com.rallit.domain.user.enums.PreferredMatchType;
import com.rallit.domain.user.enums.PreferredTimeSlot;
import com.rallit.domain.user.enums.UserRole;
import com.rallit.domain.user.enums.UserStatus;
import com.rallit.global.entity.BaseEntity;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.JoinTable;
import jakarta.persistence.ManyToMany;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.BatchSize;

@Getter
@Entity
@Table(name = "users")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class User extends BaseEntity {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 30)
	private UserRole role;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 30)
	private UserStatus status;

	@Column(unique = true, length = 20)
	private String nickname;

	@Column(length = 320)
	private String email;

	@Column(length = 80)
	private String profileImageKey;

	@Enumerated(EnumType.STRING)
	@Column(length = 30)
	private Gender gender;

	@Enumerated(EnumType.STRING)
	@Column(length = 30)
	private AgeGroup ageGroup;

	private LocalDate tennisStartedOn;

	@Column(precision = 2, scale = 1)
	private BigDecimal ntrp;

	@Column(nullable = false)
	private boolean sameGenderOnly;

	@Column(nullable = false)
	private boolean proposalEnabled = true;

	private Instant withdrawnAt;

	@BatchSize(size = 100)
	@ElementCollection
	@CollectionTable(name = "user_preferred_match_type", joinColumns = @JoinColumn(name = "user_id"))
	@Enumerated(EnumType.STRING)
	@Column(name = "match_type", nullable = false, length = 30)
	private Set<PreferredMatchType> preferredMatchTypes = new HashSet<>();

	@ManyToMany
	@JoinTable(name = "user_activity_areas",
			joinColumns = @JoinColumn(name = "user_id"),
			inverseJoinColumns = @JoinColumn(name = "area_id"))
	private Set<Area> activityAreas = new HashSet<>();

	@ElementCollection
	@CollectionTable(name = "user_preferred_time_slot", joinColumns = @JoinColumn(name = "user_id"))
	@Enumerated(EnumType.STRING)
	@Column(name = "time_slot", nullable = false, length = 30)
	private Set<PreferredTimeSlot> preferredTimeSlots = new HashSet<>();

	@ManyToMany
	@JoinTable(name = "user_favorite_areas",
			joinColumns = @JoinColumn(name = "user_id"),
			inverseJoinColumns = @JoinColumn(name = "area_id"))
	private Set<Area> favoriteAreas = new HashSet<>();

	public static User signUp() {
		User user = new User();
		user.role = UserRole.USER;
		user.status = UserStatus.ONBOARDING;
		return user;
	}

	public static User signUp(String nickname, String verifiedEmail) {
		User user = signUp();
		user.nickname = nickname;
		user.updateVerifiedEmail(verifiedEmail);
		return user;
	}

	public String replaceProfileImage(String key) {
		String previous = profileImageKey;
		profileImageKey = key;
		return previous;
	}

	public void updateVerifiedEmail(String email) {
		this.email = Objects.requireNonNull(email);
	}

	public YearMonth getTennisStartedOn() {
		return tennisStartedOn == null ? null : YearMonth.from(tennisStartedOn);
	}

	public Integer experienceYears(YearMonth currentMonth) {
		YearMonth startedOn = getTennisStartedOn();
		return startedOn == null ? null : (int) ChronoUnit.YEARS.between(startedOn, currentMonth);
	}

	public boolean isWithdrawn() {
		return status == UserStatus.WITHDRAWN;
	}

	public boolean isOnboardingCompleted() {
		return status == UserStatus.ACTIVE;
	}

	public void completeOnboarding(OnboardingProfile profile) {
		if (status != UserStatus.ONBOARDING) {
			throw new IllegalStateException("User is not awaiting onboarding");
		}
		nickname = profile.nickname();
		gender = profile.gender();
		ageGroup = profile.ageGroup();
		tennisStartedOn = profile.tennisStartedOn().atDay(1);
		ntrp = profile.ntrp();
		applyMatchPreferences(profile.matchPreferences());
		status = UserStatus.ACTIVE;
	}

	public boolean hasOnboardingProfile(OnboardingProfile profile) {
		return Objects.equals(nickname, profile.nickname())
				&& gender == profile.gender()
				&& ageGroup == profile.ageGroup()
				&& Objects.equals(getTennisStartedOn(), profile.tennisStartedOn())
				&& ntrp != null && ntrp.compareTo(profile.ntrp()) == 0
				&& sameGenderOnly == profile.sameGenderOnly()
				&& preferredMatchTypes.equals(profile.preferredMatchTypes())
				&& areaCodes(activityAreas).equals(areaCodes(profile.activityAreas()))
				&& preferredTimeSlots.equals(profile.preferredTimeSlots());
	}

	public void updateProfile(String nickname, Gender gender, AgeGroup ageGroup, BigDecimal ntrp,
			MatchPreferences preferences) {
		requireActive();
		this.nickname = nickname;
		this.gender = gender;
		this.ageGroup = ageGroup;
		this.ntrp = ntrp;
		applyMatchPreferences(preferences);
	}

	public void updateMatchPreferences(MatchPreferences preferences) {
		requireActive();
		applyMatchPreferences(preferences);
	}

	public void changeProposalEnabled(boolean enabled) {
		requireActive();
		proposalEnabled = enabled;
	}

	public void addFavoriteArea(Area area) {
		requireActive();
		favoriteAreas.add(area);
	}

	public void removeFavoriteArea(String areaCode) {
		requireActive();
		favoriteAreas.removeIf(area -> area.getCode().equals(areaCode));
	}

	public boolean canReceiveProposals() {
		return status == UserStatus.ACTIVE && proposalEnabled
				&& !preferredTimeSlots.isEmpty() && !preferredMatchTypes.isEmpty();
	}

	private void requireActive() {
		if (status != UserStatus.ACTIVE) {
			throw new IllegalStateException("User has not completed onboarding");
		}
	}

	private void applyMatchPreferences(MatchPreferences preferences) {
		sameGenderOnly = preferences.sameGenderOnly();
		preferredMatchTypes.clear();
		preferredMatchTypes.addAll(preferences.preferredMatchTypes());
		activityAreas.clear();
		activityAreas.addAll(preferences.activityAreas());
		preferredTimeSlots.clear();
		preferredTimeSlots.addAll(preferences.preferredTimeSlots());
	}

	private Set<String> areaCodes(Set<Area> areas) {
		return areas.stream().map(Area::getCode).collect(Collectors.toSet());
	}
}

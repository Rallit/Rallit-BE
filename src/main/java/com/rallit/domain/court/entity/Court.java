package com.rallit.domain.court.entity;

import java.math.BigDecimal;

import com.rallit.domain.region.entity.Area;
import com.rallit.global.entity.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Getter
@Entity
@Table(name = "court")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Court extends BaseEntity {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@Column(nullable = false, length = 100)
	private String name;

	@Column(nullable = false)
	private String address;

	@Column(nullable = false, precision = 9, scale = 6)
	private BigDecimal latitude;

	@Column(nullable = false, precision = 9, scale = 6)
	private BigDecimal longitude;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "area_id")
	private Area area;

	@Column(length = 500)
	private String thumbnailImageKey;

	@Column(length = 30, unique = true)
	private String kakaoPlaceId;

	@Builder
	private Court(String name, String address, BigDecimal latitude, BigDecimal longitude, Area area,
			String thumbnailImageKey, String kakaoPlaceId) {
		this.name = name;
		this.address = address;
		this.latitude = latitude;
		this.longitude = longitude;
		this.area = area;
		this.thumbnailImageKey = thumbnailImageKey;
		this.kakaoPlaceId = kakaoPlaceId;
	}

	public String replaceThumbnail(String key) {
		String previous = thumbnailImageKey;
		thumbnailImageKey = key;
		return previous;
	}
}

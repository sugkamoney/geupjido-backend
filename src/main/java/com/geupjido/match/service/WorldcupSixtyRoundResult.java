package com.geupjido.match.service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/** 일반 월드컵 하루 1~60판에서 계산한 성향과 네 지표. */
public record WorldcupSixtyRoundResult(
	int selectedRounds,
	int skippedRounds,
	PersonalityType representativeType,
	Strength strength,
	String headline,
	boolean shareImageAvailable,
	List<TypeScore> types,
	List<Metric> metrics
) {
	public record Dated(LocalDate date, WorldcupSixtyRoundResult result) {
	}

	/** 동점일 때 이 선언 순서를 마지막 기준으로 사용한다. */
	public enum PersonalityType {
		LOCATION("입지 근본파"),
		NEW_BUILD("신축 개척파"),
		LARGE_COMPLEX("대단지 안정파"),
		HIDDEN_VALUE("숨은 가치 발굴파"),
		SEOUL("서울 중심파"),
		METRO_AREA("수도권 생활권파");

		private final String label;

		PersonalityType(String label) {
			this.label = label;
		}

		public String label() {
			return label;
		}
	}

	public enum Strength {
		CLEAR, EARLY
	}

	public enum MetricType {
		LOCATION, NEW_BUILD, LARGE_COMPLEX, VALUE
	}

	public enum MetricState {
		READY, INSUFFICIENT
	}

	public record TypeScore(
		PersonalityType type,
		int eligibleRounds,
		int supportingRounds,
		BigDecimal score,
		BigDecimal supportPercent
	) {
	}

	public record Metric(
		MetricType metric,
		int eligibleRounds,
		int supportingRounds,
		int minimumRounds,
		MetricState state,
		BigDecimal percent
	) {
	}
}

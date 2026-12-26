package com.geupjido.user.model;

import java.util.Locale;
import java.util.UUID;

/** 방문자 ID에서 공개용 이름과 화면 표시 번호를 결정한다. */
public final class AnonymousVisitorDisplay {

	private static final String[] TREES = {
		"소나무", "은행나무", "느티나무", "단풍나무",
		"자작나무", "벚나무", "전나무", "버드나무",
		"감나무", "동백나무", "대나무", "측백나무",
		"살구나무", "목련", "이팝나무", "회화나무"
	};
	private static final int NUMBER_RANGE = 10_000;

	private AnonymousVisitorDisplay() {
	}

	public static String name(UUID anonymousId) {
		return "익명의 " + TREES[Math.floorMod(anonymousId.hashCode(), TREES.length)];
	}

	public static String number(UUID anonymousId) {
		int number = Math.floorMod(anonymousId.getLeastSignificantBits(), NUMBER_RANGE);
		return String.format(Locale.ROOT, "%04d", number);
	}
}

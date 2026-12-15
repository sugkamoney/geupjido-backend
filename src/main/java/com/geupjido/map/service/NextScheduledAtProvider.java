package com.geupjido.map.service;

import java.time.Instant;

/** 지도 상태 카드에 노출할 다음 급지 반영 시각을 제공한다. */
public interface NextScheduledAtProvider {
	Instant nextScheduledAt();
}

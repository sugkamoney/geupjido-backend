package com.geupjido.match.service;

import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.geupjido.match.repository.WorldcupSelectionMapRepository;

@Service
public class WorldcupSelectionMapService {

	private final WorldcupSelectionMapRepository repository;
	private final WorldcupSelectionMapCalculator calculator;

	public WorldcupSelectionMapService(WorldcupSelectionMapRepository repository,
		WorldcupSelectionMapCalculator calculator) {
		this.repository = repository;
		this.calculator = calculator;
	}

	@Transactional(readOnly = true)
	public WorldcupSelectionMap get(UUID anonymousId) {
		return calculator.calculate(repository.findAllZoneCounts(anonymousId));
	}
}

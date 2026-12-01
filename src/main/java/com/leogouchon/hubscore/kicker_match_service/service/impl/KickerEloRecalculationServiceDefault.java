package com.leogouchon.hubscore.kicker_match_service.service.impl;

import com.leogouchon.hubscore.kicker_match_service.entity.KickerMatches;
import com.leogouchon.hubscore.kicker_match_service.repository.KickerMatchRepository;
import com.leogouchon.hubscore.kicker_match_service.service.KickerEloRecalculationService;
import com.leogouchon.hubscore.kicker_match_service.service.KickerEloService;
import com.leogouchon.hubscore.kicker_match_service.service.PlayerMatchFactsViewService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class KickerEloRecalculationServiceDefault implements KickerEloRecalculationService {
    private final KickerMatchRepository matchRepository;
    private final List<KickerEloService> eloServices;
    private final PlayerMatchFactsViewService playerMatchFactsViewService;

    public KickerEloRecalculationServiceDefault(KickerMatchRepository matchRepository,
                                                List<KickerEloService> eloServices,
                                                PlayerMatchFactsViewService playerMatchFactsViewService) {
        this.matchRepository = matchRepository;
        this.eloServices = eloServices;
        this.playerMatchFactsViewService = playerMatchFactsViewService;
    }

    @Override
    @Transactional
    public void recalculateElo() {
        matchRepository.lockForEloRecalculation();
        List<KickerMatches> matches = matchRepository.getAllByOrderByCreatedAtAsc();
        eloServices.forEach(eloService -> eloService.recalculateAll(matches));
        playerMatchFactsViewService.refreshAfterCommit();
    }
}

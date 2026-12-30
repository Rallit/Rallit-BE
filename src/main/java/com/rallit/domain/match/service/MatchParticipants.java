package com.rallit.domain.match.service;

import java.util.List;
import java.util.stream.Stream;

import com.rallit.domain.match.entity.Match;
import com.rallit.domain.match.entity.MatchApplication;
import com.rallit.domain.match.enums.MatchApplicationStatus;
import com.rallit.domain.match.repository.MatchApplicationRepository;
import com.rallit.domain.user.entity.User;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class MatchParticipants {

	private final MatchApplicationRepository applications;

	public List<User> findAll(Match match) {
		return Stream.concat(Stream.of(match.getHost()),
				applications.findAllWithApplicantByMatchIdAndStatusIn(match.getId(),
						List.of(MatchApplicationStatus.CONFIRMED)).stream().map(MatchApplication::getApplicant)).toList();
	}
}

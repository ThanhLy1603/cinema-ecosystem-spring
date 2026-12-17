package com.cinema.modules.community.service.interfaces;

import com.cinema.modules.community.dto.response.MovieRatingSummaryResponse;
import com.cinema.modules.community.dto.response.MovieReviewSummaryResponse;
import com.cinema.modules.community.dto.response.ReviewedMovieResponse;

import java.util.Collection;
import java.util.List;

public interface IMovieRatingService {

    List<MovieRatingSummaryResponse> findSummaries(Collection<Long> movieIds);

    MovieReviewSummaryResponse findReviewSummary(Long movieId);

    List<ReviewedMovieResponse> findMostReviewedMovies(int limit);
}

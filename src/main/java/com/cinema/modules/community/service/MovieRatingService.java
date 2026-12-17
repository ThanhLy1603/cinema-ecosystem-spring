package com.cinema.modules.community.service;

import com.cinema.common.exception.AppException;
import com.cinema.modules.community.dto.response.MovieRatingSummaryResponse;
import com.cinema.modules.community.dto.response.MovieReviewSummaryResponse;
import com.cinema.modules.community.dto.response.RatingCountResponse;
import com.cinema.modules.community.dto.response.ReviewedMovieResponse;
import com.cinema.modules.community.repository.jdbc.MovieReviewQueryRepository;
import com.cinema.modules.community.repository.jpa.MovieReviewRepository;
import com.cinema.modules.community.repository.projection.RatingCountRow;
import com.cinema.modules.community.repository.projection.ReviewedMovieRow;
import com.cinema.modules.community.service.interfaces.IMovieRatingService;
import com.cinema.modules.movie.dto.response.MovieInfoResponse;
import com.cinema.modules.movie.enums.MovieStatus;
import com.cinema.modules.movie.service.interfaces.IMovieQueryService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

@Service
@RequiredArgsConstructor
public class MovieRatingService implements IMovieRatingService {

    private static final int MAX_MOVIE_IDS = 100;
    private static final int MIN_RATING = 1;
    private static final int MAX_RATING = 10;
    private static final int DEFAULT_MOST_REVIEWED_LIMIT = 5;
    private static final int MAX_MOST_REVIEWED_LIMIT = 20;

    private final MovieReviewRepository movieReviewRepository;
    private final MovieReviewQueryRepository movieReviewQueryRepository;
    private final IMovieQueryService movieQueryService;

    @Transactional(readOnly = true)
    @Override
    public List<MovieRatingSummaryResponse> findSummaries(Collection<Long> movieIds) {
        if (movieIds.isEmpty()) {
            return List.of();
        }
        List<Long> limitedMovieIds = movieIds.stream().distinct().limit(MAX_MOVIE_IDS).toList();
        return movieReviewRepository.summarizeByMovieIds(limitedMovieIds);
    }

    @Transactional(readOnly = true)
    @Override
    public MovieReviewSummaryResponse findReviewSummary(Long movieId) {
        MovieInfoResponse movieInfoResponse = movieQueryService.findMovieInfos(List.of(movieId)).get(movieId);
        if (movieInfoResponse == null || movieInfoResponse.deleted() || movieInfoResponse.status() == MovieStatus.DRAFT) {
            throw new AppException("Không tìm thấy phim", HttpStatus.NOT_FOUND, "MOVIE_NOT_FOUND");
        }
        Map<Integer, RatingCountRow> ratingCountRows = movieReviewQueryRepository.countByRating(movieId).stream()
                .collect(Collectors.toMap(RatingCountRow::rating, Function.identity()));
        long reviewCount = ratingCountRows.values().stream().mapToLong(RatingCountRow::reviewCount).sum();
        long verifiedCount = ratingCountRows.values().stream().mapToLong(RatingCountRow::verifiedCount).sum();
        long ratingTotal = ratingCountRows.values().stream()
                .mapToLong(ratingCountRow -> (long) ratingCountRow.rating() * ratingCountRow.reviewCount()).sum();
        double averageRating = reviewCount == 0 ? 0 : (double) ratingTotal / reviewCount;
        List<RatingCountResponse> ratingCountResponses = IntStream.rangeClosed(MIN_RATING, MAX_RATING)
                .map(rating -> MAX_RATING + MIN_RATING - rating)
                .mapToObj(rating -> {
                    RatingCountRow ratingCountRow = ratingCountRows.get(rating);
                    return new RatingCountResponse(rating, ratingCountRow == null ? 0 : ratingCountRow.reviewCount());
                })
                .toList();
        return new MovieReviewSummaryResponse(movieId, averageRating, reviewCount, verifiedCount, ratingCountResponses);
    }

    @Transactional(readOnly = true)
    @Override
    public List<ReviewedMovieResponse> findMostReviewedMovies(int limit) {
        int safeLimit = limit <= 0 ? DEFAULT_MOST_REVIEWED_LIMIT : Math.min(limit, MAX_MOST_REVIEWED_LIMIT);
        List<ReviewedMovieRow> reviewedMovieRows = movieReviewQueryRepository.findMostReviewedMovies(safeLimit);
        Map<Long, MovieInfoResponse> movieInfoResponses = movieQueryService.findMovieInfos(
                reviewedMovieRows.stream().map(ReviewedMovieRow::movieId).toList());
        return reviewedMovieRows.stream()
                .filter(reviewedMovieRow -> movieInfoResponses.containsKey(reviewedMovieRow.movieId()))
                .map(reviewedMovieRow -> {
                    MovieInfoResponse movieInfoResponse = movieInfoResponses.get(reviewedMovieRow.movieId());
                    return new ReviewedMovieResponse(reviewedMovieRow.movieId(), movieInfoResponse.title(),
                            movieInfoResponse.slug(), movieInfoResponse.posterUrl(),
                            reviewedMovieRow.averageRating(), reviewedMovieRow.reviewCount());
                })
                .toList();
    }
}

package com.cinema.modules.community.service;

import com.cinema.common.exception.AppException;
import com.cinema.common.response.PageResponse;
import com.cinema.modules.auth.service.interfaces.IUserQueryService;
import com.cinema.modules.booking.service.interfaces.ITicketPurchaseQueryService;
import com.cinema.modules.community.dto.request.MovieReviewRequest;
import com.cinema.modules.community.dto.response.MovieReviewResponse;
import com.cinema.modules.community.dto.response.RecentMovieReviewResponse;
import com.cinema.modules.community.dto.response.ReviewReactionResponse;
import com.cinema.modules.community.entity.MovieReview;
import com.cinema.modules.community.enums.ReviewReactionType;
import com.cinema.modules.community.repository.jdbc.ReviewReactionRepository;
import com.cinema.modules.community.repository.jpa.MovieReviewRepository;
import com.cinema.modules.community.service.interfaces.IMovieReviewService;
import com.cinema.modules.movie.dto.response.MovieInfoResponse;
import com.cinema.modules.movie.enums.MovieStatus;
import com.cinema.modules.movie.service.interfaces.IMovieQueryService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.util.Optional;

@Service
@RequiredArgsConstructor
public class MovieReviewService implements IMovieReviewService {

    private static final int DEFAULT_PAGE_SIZE = 20;
    private static final int MAX_PAGE_SIZE = 100;

    private final MovieReviewRepository movieReviewRepository;
    private final ReviewReactionRepository reviewReactionRepository;
    private final IMovieQueryService movieQueryService;
    private final ITicketPurchaseQueryService ticketPurchaseQueryService;
    private final IUserQueryService userQueryService;

    @Override
    @Transactional(readOnly = true)
    public PageResponse<MovieReviewResponse> findReviews(Long movieId, Long viewerId, int page, int size) {
        requirePublicMovie(movieId);
        Page<MovieReview> movieReviewPage = movieReviewRepository.findRecentByMovieId(movieId, reviewPageRequest(page, size));
        return PageResponse.of(movieReviewPage, toResponses(movieReviewPage.getContent(), viewerId));
    }

    @Override
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public PageResponse<RecentMovieReviewResponse> findRecentReviews(int page, int size) {
        Page<MovieReview> movieReviewPage = movieReviewRepository.findRecentPublicReviews(reviewPageRequest(page, size));
        Map<Long, MovieInfoResponse> movieInfoResponses = movieQueryService.findMovieInfos(
                movieReviewPage.getContent().stream().map(MovieReview::getMovieId).distinct().toList());
        List<RecentMovieReviewResponse> recentMovieReviewResponses = toResponses(movieReviewPage.getContent(), null)
                .stream().map(movieReviewResponse -> {
                    MovieInfoResponse movieInfoResponse = movieInfoResponses.get(movieReviewResponse.movieId());
                    return new RecentMovieReviewResponse(movieReviewResponse, movieInfoResponse.title(),
                            movieInfoResponse.slug(), movieInfoResponse.posterUrl());
                }).toList();
        return PageResponse.of(movieReviewPage, recentMovieReviewResponses);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<MovieReviewResponse> findOwnReview(Long movieId, Long userId) {
        requirePublicMovie(movieId);
        return movieReviewRepository.findByMovieIdAndUserId(movieId, userId)
                .map(movieReview -> toResponses(List.of(movieReview), userId).getFirst());
    }

    @Override
    @Transactional
    public MovieReviewResponse createReview(Long movieId, Long userId, MovieReviewRequest movieReviewRequest) {
        requirePublicMovie(movieId);
        boolean verifiedBuyer = ticketPurchaseQueryService.hasPaidTicketForMovie(userId, movieId);
        int inserted = movieReviewRepository.insertIfAbsent(movieId, userId, movieReviewRequest.rating().intValueExact(),
                movieReviewRequest.content().strip(), verifiedBuyer);
        if (inserted == 0) {
            throw new AppException("Bạn đã đánh giá phim này", HttpStatus.CONFLICT, "MOVIE_REVIEW_ALREADY_EXISTS");
        }
        MovieReview movieReview = movieReviewRepository.findByMovieIdAndUserId(movieId, userId).orElseThrow();
        return toResponses(List.of(movieReview), userId).getFirst();
    }

    @Override
    @Transactional
    public MovieReviewResponse updateReview(
            Long movieId, Long reviewId, Long userId, MovieReviewRequest movieReviewRequest) {
        MovieReview movieReview = requireReview(movieId, reviewId);
        if (!movieReview.getUserId().equals(userId)) {
            throw new AppException("Bạn chỉ có thể sửa đánh giá của mình", HttpStatus.FORBIDDEN, "ACCESS_DENIED");
        }
        movieReview.setRating(movieReviewRequest.rating().intValueExact());
        movieReview.setContent(movieReviewRequest.content().strip());
        return toResponses(List.of(movieReview), userId).getFirst();
    }

    @Override
    @Transactional
    public ReviewReactionResponse setReaction(
            Long movieId, Long reviewId, Long userId, ReviewReactionType reviewReactionType) {
        MovieReview movieReview = requireReview(movieId, reviewId);
        if (movieReview.getUserId().equals(userId)) {
            throw new AppException("Bạn không thể tương tác với đánh giá của mình", HttpStatus.FORBIDDEN, "ACCESS_DENIED");
        }
        reviewReactionRepository.save(reviewId, userId, reviewReactionType);
        return getReactionSummary(reviewId, userId);
    }

    @Override
    @Transactional
    public ReviewReactionResponse removeReaction(Long movieId, Long reviewId, Long userId) {
        requireReview(movieId, reviewId);
        reviewReactionRepository.delete(reviewId, userId);
        return getReactionSummary(reviewId, userId);
    }

    private void requirePublicMovie(Long movieId) {
        MovieInfoResponse movieInfoResponse = movieQueryService.findMovieInfos(List.of(movieId)).get(movieId);
        if (movieInfoResponse == null || movieInfoResponse.deleted() || movieInfoResponse.status() == MovieStatus.DRAFT) {
            throw new AppException("Không tìm thấy phim", HttpStatus.NOT_FOUND, "MOVIE_NOT_FOUND");
        }
    }

    private MovieReview requireReview(Long movieId, Long reviewId) {
        requirePublicMovie(movieId);
        return movieReviewRepository.findByIdAndMovieId(reviewId, movieId)
                .orElseThrow(() -> new AppException("Không tìm thấy đánh giá", HttpStatus.NOT_FOUND, "MOVIE_REVIEW_NOT_FOUND"));
    }

    private ReviewReactionResponse getReactionSummary(Long reviewId, Long userId) {
        return reviewReactionRepository.findSummaries(List.of(reviewId), userId)
                .getOrDefault(reviewId, ReviewReactionResponse.EMPTY);
    }

    private PageRequest reviewPageRequest(int page, int size) {
        int pageIndex = Math.max(page, 0);
        int pageSize = size <= 0 ? DEFAULT_PAGE_SIZE : Math.min(size, MAX_PAGE_SIZE);
        if ((long) pageIndex * pageSize > Integer.MAX_VALUE) {
            throw new AppException("Số trang vượt quá giới hạn", HttpStatus.BAD_REQUEST, "INVALID_PARAMETER");
        }
        return PageRequest.of(pageIndex, pageSize);
    }

    private List<MovieReviewResponse> toResponses(List<MovieReview> movieReviews, Long viewerId) {
        Map<Long, String> authorNames = userQueryService.findDisplayNames(
                movieReviews.stream().map(MovieReview::getUserId).distinct().toList());
        Map<Long, ReviewReactionResponse> reviewReactionResponses = reviewReactionRepository.findSummaries(
                movieReviews.stream().map(MovieReview::getId).toList(), viewerId);
        return movieReviews.stream()
                .map(movieReview -> new MovieReviewResponse(
                        movieReview.getId(), movieReview.getMovieId(), authorNames.get(movieReview.getUserId()),
                        movieReview.getRating(), movieReview.getContent(), Boolean.TRUE.equals(movieReview.getVerifiedBuyer()),
                        movieReview.getUserId().equals(viewerId), movieReview.getCreatedAt(),
                        reviewReactionResponses.getOrDefault(movieReview.getId(), ReviewReactionResponse.EMPTY)))
                .toList();
    }
}

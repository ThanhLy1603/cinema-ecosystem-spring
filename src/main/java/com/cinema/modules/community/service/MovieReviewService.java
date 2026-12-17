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
import com.cinema.modules.community.enums.ReviewSort;
import com.cinema.modules.community.repository.jdbc.MovieReviewQueryRepository;
import com.cinema.modules.community.repository.jdbc.ReviewReactionRepository;
import com.cinema.modules.community.repository.jpa.MovieReviewRepository;
import com.cinema.modules.community.service.interfaces.IMovieReviewService;
import com.cinema.modules.movie.dto.response.MovieInfoResponse;
import com.cinema.modules.movie.enums.MovieStatus;
import com.cinema.modules.movie.service.interfaces.IMovieQueryService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@Service
@RequiredArgsConstructor
public class MovieReviewService implements IMovieReviewService {

    private static final int DEFAULT_PAGE_SIZE = 20;
    private static final int MAX_PAGE_SIZE = 100;
    private static final int MIN_RATING = 1;
    private static final int MAX_RATING = 10;

    private final MovieReviewRepository movieReviewRepository;
    private final ReviewReactionRepository reviewReactionRepository;
    private final IMovieQueryService movieQueryService;
    private final ITicketPurchaseQueryService ticketPurchaseQueryService;
    private final IUserQueryService userQueryService;
    private final MovieReviewQueryRepository movieReviewQueryRepository;

    @Override
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public PageResponse<MovieReviewResponse> findReviews(
            Long movieId, Long viewerId, ReviewSort reviewSort, Integer rating, int page, int size) {
        requirePublicMovie(movieId);
        validateRatingFilter(rating);
        int pageIndex = pageIndex(page);
        int pageSize = pageSize(size);
        List<MovieReview> movieReviews = loadInOrder(movieReviewQueryRepository.findReviewIds(
                movieId, rating, reviewSort, pageSize, (long) pageIndex * pageSize));
        long totalElements = movieReviewQueryRepository.countReviews(movieId, rating);
        return toPage(toResponses(movieReviews, viewerId), pageIndex, pageSize, totalElements);
    }

    @Override
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public PageResponse<RecentMovieReviewResponse> findRecentReviews(
            Long movieId, Long viewerId, ReviewSort reviewSort, int page, int size) {
        int pageIndex = pageIndex(page);
        int pageSize = pageSize(size);
        List<MovieReview> movieReviews = loadInOrder(movieReviewQueryRepository.findReviewIds(
                movieId, null, reviewSort, pageSize, (long) pageIndex * pageSize));
        long totalElements = movieReviewQueryRepository.countReviews(movieId, null);
        Map<Long, MovieInfoResponse> movieInfoResponses = movieQueryService.findMovieInfos(
                movieReviews.stream().map(MovieReview::getMovieId).distinct().toList());
        List<RecentMovieReviewResponse> recentMovieReviewResponses = toResponses(movieReviews, viewerId)
                .stream().map(movieReviewResponse -> {
                    MovieInfoResponse movieInfoResponse = movieInfoResponses.get(movieReviewResponse.movieId());
                    return new RecentMovieReviewResponse(movieReviewResponse, movieInfoResponse.title(),
                            movieInfoResponse.slug(), movieInfoResponse.posterUrl());
                }).toList();
        return toPage(recentMovieReviewResponses, pageIndex, pageSize, totalElements);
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

    private static void validateRatingFilter(Integer rating) {
        if (rating != null && (rating < MIN_RATING || rating > MAX_RATING)) {
            throw new AppException("Điểm lọc phải từ 1 đến 10", HttpStatus.BAD_REQUEST, "INVALID_PARAMETER");
        }
    }

    private static int pageIndex(int page) {
        int pageIndex = Math.max(page, 0);
        if ((long) pageIndex * MAX_PAGE_SIZE > Integer.MAX_VALUE) {
            throw new AppException("Số trang vượt quá giới hạn", HttpStatus.BAD_REQUEST, "INVALID_PARAMETER");
        }
        return pageIndex;
    }

    private static int pageSize(int size) {
        return size <= 0 ? DEFAULT_PAGE_SIZE : Math.min(size, MAX_PAGE_SIZE);
    }

    private static <T> PageResponse<T> toPage(List<T> content, int pageIndex, int pageSize, long totalElements) {
        int totalPages = (int) ((totalElements + pageSize - 1) / pageSize);
        return new PageResponse<>(content, pageIndex, pageSize, totalElements, totalPages);
    }

    private List<MovieReview> loadInOrder(List<Long> reviewIds) {
        if (reviewIds.isEmpty()) {
            return List.of();
        }
        Map<Long, Integer> positions = new HashMap<>();
        for (int i = 0; i < reviewIds.size(); i++) {
            positions.put(reviewIds.get(i), i);
        }
        return movieReviewRepository.findAllById(reviewIds).stream()
                .sorted(Comparator.comparing(movieReview -> positions.get(movieReview.getId())))
                .toList();
    }

    private List<MovieReviewResponse> toResponses(List<MovieReview> movieReviews, Long viewerId) {
        Map<Long, String> authorNames = userQueryService.findDisplayNames(
                movieReviews.stream().map(MovieReview::getUserId).distinct().toList());
        List<Long> reviewIds = movieReviews.stream().map(MovieReview::getId).toList();
        Map<Long, ReviewReactionResponse> reviewReactionResponses = reviewReactionRepository.findSummaries(reviewIds, viewerId);
        Map<Long, Long> commentCounts = movieReviewQueryRepository.countActiveComments(reviewIds);
        return movieReviews.stream()
                .map(movieReview -> new MovieReviewResponse(
                        movieReview.getId(), movieReview.getMovieId(), authorNames.get(movieReview.getUserId()),
                        movieReview.getRating(), movieReview.getContent(), Boolean.TRUE.equals(movieReview.getVerifiedBuyer()),
                        movieReview.getUserId().equals(viewerId), movieReview.getCreatedAt(),
                        reviewReactionResponses.getOrDefault(movieReview.getId(), ReviewReactionResponse.EMPTY),
                        commentCounts.getOrDefault(movieReview.getId(), 0L)))
                .toList();
    }
}

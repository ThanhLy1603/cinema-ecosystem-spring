package com.cinema.modules.ai.tool;

import com.cinema.common.exception.AppException;
import com.cinema.common.response.PageResponse;
import com.cinema.common.util.BusinessZone;
import com.cinema.common.util.VndFormatter;
import com.cinema.modules.ai.dto.response.AiMovieCardResponse;
import com.cinema.modules.ai.dto.response.AiSeatSuggestionCardResponse;
import com.cinema.modules.ai.dto.response.AiShowtimeGroupResponse;
import com.cinema.modules.ai.dto.response.AiShowtimeListCardResponse;
import com.cinema.modules.ai.util.SearchKeyword;
import com.cinema.modules.booking.dto.response.SeatSuggestionOptionResponse;
import com.cinema.modules.booking.dto.response.SeatSuggestionResponse;
import com.cinema.modules.booking.dto.response.SuggestedSeatResponse;
import com.cinema.modules.booking.enums.SeatZonePreference;
import com.cinema.modules.booking.service.interfaces.ISeatSuggestionService;
import com.cinema.modules.cinema.dto.response.CinemaResponse;
import com.cinema.modules.cinema.dto.response.SeatTypeResponse;
import com.cinema.modules.cinema.service.interfaces.ICinemaPublicService;
import com.cinema.modules.movie.dto.response.GenreResponse;
import com.cinema.modules.movie.dto.response.MovieCastResponse;
import com.cinema.modules.movie.dto.response.MovieDetailResponse;
import com.cinema.modules.movie.dto.response.MovieResponse;
import com.cinema.modules.movie.enums.CastRoleType;
import com.cinema.modules.movie.enums.MovieStatus;
import com.cinema.modules.movie.service.interfaces.IMoviePublicService;
import com.cinema.modules.showtime.dto.response.PublicMovieShowtimesResponse;
import com.cinema.modules.showtime.dto.response.PublicShowtimeResponse;
import com.cinema.modules.showtime.service.interfaces.IShowtimePublicService;
import lombok.RequiredArgsConstructor;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

@Component
@RequiredArgsConstructor
public class AiCinemaTools {

    public static final String SESSION_KEY = "aiToolSession";
    static final int MAX_SEARCH_DAYS_AHEAD = 30;
    static final int MAX_CINEMAS = 10;
    static final int MAX_GROUPS = 6;
    static final int MAX_SHOWTIMES_PER_GROUP = 8;
    static final int PUBLIC_MOVIE_PAGE_SIZE = 100;
    static final int MAX_DESCRIPTION_LENGTH = 600;
    static final int MAX_LISTED_NAMES = 10;
    static final int MAX_LISTED_ACTORS = 6;
    private static final DateTimeFormatter DATE_FORMATTER = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final DateTimeFormatter TIME_FORMATTER = DateTimeFormatter.ofPattern("HH:mm");
    private static final DateTimeFormatter INPUT_TIME_FORMATTER = DateTimeFormatter.ofPattern("H:mm");

    private final IShowtimePublicService showtimePublicService;
    private final ICinemaPublicService cinemaPublicService;
    private final IMoviePublicService moviePublicService;
    private final ISeatSuggestionService seatSuggestionService;
    private final Clock clock;

    @Tool(name = "searchShowtimes", description = """
            Tra cứu các suất chiếu còn đặt vé được, lấy từ lịch chiếu thật của rạp. Lọc theo phim, rạp hoặc thành phố, \
            ngày chiếu và khung giờ bắt đầu. Mỗi suất có showtimeId để dùng cho suggestSeats.""")
    public String searchShowtimes(
            @ToolParam(required = false, description = "Tên phim, có dấu hoặc không dấu. Bỏ trống để xem mọi phim.")
            String movieKeyword,
            @ToolParam(required = false, description = "Tên rạp, khu vực hoặc thành phố. Bỏ trống để xem mọi rạp.")
            String cinemaKeyword,
            @ToolParam(required = false, description = "Ngày chiếu dạng yyyy-MM-dd theo giờ Việt Nam. Bỏ trống là hôm nay.")
            String date,
            @ToolParam(required = false, description = "Chỉ lấy suất bắt đầu từ giờ này, dạng HH:mm. Buổi tối dùng 17:00.")
            String fromTime,
            @ToolParam(required = false, description = "Chỉ lấy suất bắt đầu trước hoặc đúng giờ này, dạng HH:mm.")
            String toTime,
            ToolContext toolContext) {
        LocalDate today = today();
        LocalDate showDate;
        LocalTime fromLocalTime;
        LocalTime toLocalTime;
        try {
            showDate = isBlank(date) ? today : LocalDate.parse(date.strip());
        } catch (DateTimeParseException dateTimeParseException) {
            return "Ngày \"" + date + "\" không hợp lệ, hãy dùng dạng yyyy-MM-dd.";
        }
        try {
            fromLocalTime = isBlank(fromTime) ? null : LocalTime.parse(fromTime.strip(), INPUT_TIME_FORMATTER);
            toLocalTime = isBlank(toTime) ? null : LocalTime.parse(toTime.strip(), INPUT_TIME_FORMATTER);
        } catch (DateTimeParseException dateTimeParseException) {
            return "Giờ không hợp lệ, hãy dùng dạng HH:mm.";
        }
        if (showDate.isBefore(today)) {
            return "Không tra được suất chiếu của ngày đã qua. Hôm nay là " + today.format(DATE_FORMATTER) + ".";
        }
        if (showDate.isAfter(today.plusDays(MAX_SEARCH_DAYS_AHEAD))) {
            return "Chỉ tra được lịch chiếu trong " + MAX_SEARCH_DAYS_AHEAD + " ngày tới.";
        }

        List<CinemaResponse> allCinemaResponses = cinemaPublicService.findPublicCinemas(null);
        List<CinemaResponse> cinemaResponses = allCinemaResponses.stream()
                .filter(cinemaResponse -> SearchKeyword.matches(cinemaKeyword, cinemaResponse.name(),
                        cinemaResponse.slug(), cinemaResponse.city(), cinemaResponse.address()))
                .toList();
        if (cinemaResponses.isEmpty()) {
            return "Không tìm thấy rạp khớp với \"" + cinemaKeyword + "\". Các rạp đang mở: "
                    + joinNames(allCinemaResponses.stream().map(CinemaResponse::name).toList()) + ".";
        }

        Set<Long> movieIds = null;
        if (!SearchKeyword.isBlank(movieKeyword)) {
            List<MovieResponse> nowShowingMovieResponses = findPublicMovies(List.of(MovieStatus.NOW_SHOWING));
            List<MovieResponse> matchedMovieResponses =
                    findPublicMovies(List.of(MovieStatus.NOW_SHOWING, MovieStatus.COMING_SOON)).stream()
                            .filter(movieResponse -> matchesMovie(movieKeyword, movieResponse))
                            .toList();
            if (matchedMovieResponses.isEmpty()) {
                return "Không tìm thấy phim đang chiếu hoặc sắp chiếu khớp với \"" + movieKeyword + "\". Phim đang chiếu: "
                        + joinNames(nowShowingMovieResponses.stream().map(MovieResponse::title).toList()) + ".";
            }
            movieIds = matchedMovieResponses.stream().map(MovieResponse::id).collect(Collectors.toSet());
        }

        List<AiShowtimeGroupResponse> aiShowtimeGroupResponses = findShowtimeGroups(
                cinemaResponses, showDate, movieIds, fromLocalTime, toLocalTime);
        String filterDescription = describeFilters(movieKeyword, cinemaKeyword, fromLocalTime, toLocalTime);
        if (aiShowtimeGroupResponses.isEmpty()) {
            return "Không có suất chiếu nào còn đặt được vào ngày " + showDate.format(DATE_FORMATTER) + filterDescription
                    + ". Có thể gợi ý khách thử ngày khác, rạp khác hoặc khung giờ khác.";
        }
        List<AiShowtimeGroupResponse> shownAiShowtimeGroupResponses = aiShowtimeGroupResponses.stream()
                .limit(MAX_GROUPS)
                .map(AiCinemaTools::limitShowtimes)
                .toList();
        session(toolContext).addCard(new AiShowtimeListCardResponse(showDate, shownAiShowtimeGroupResponses));
        return describeShowtimes(showDate, filterDescription, shownAiShowtimeGroupResponses,
                countShowtimes(aiShowtimeGroupResponses) - countShowtimes(shownAiShowtimeGroupResponses));
    }

    @Tool(name = "getMovieInfo", description = """
            Tra thông tin một bộ phim trong hệ thống: trạng thái chiếu, ngày khởi chiếu, thời lượng, phân loại độ tuổi, \
            thể loại, đạo diễn, diễn viên và nội dung tóm tắt.""")
    public String getMovieInfo(
            @ToolParam(description = "Tên phim, có dấu hoặc không dấu.") String movieKeyword,
            ToolContext toolContext) {
        if (SearchKeyword.isBlank(movieKeyword)) {
            return "Cần tên phim để tra cứu.";
        }
        String keywordText = SearchKeyword.toSearchText(movieKeyword);
        List<MovieResponse> matchedMovieResponses = findPublicMovies(
                List.of(MovieStatus.NOW_SHOWING, MovieStatus.COMING_SOON, MovieStatus.ENDED)).stream()
                .filter(movieResponse -> matchesMovie(movieKeyword, movieResponse))
                .sorted(Comparator.comparing((MovieResponse movieResponse) -> !isExactMovieMatch(keywordText, movieResponse)))
                .toList();
        if (matchedMovieResponses.isEmpty()) {
            return "Không tìm thấy phim khớp với \"" + movieKeyword + "\" trong hệ thống.";
        }
        MovieResponse movieResponse = matchedMovieResponses.getFirst();
        MovieDetailResponse movieDetailResponse;
        try {
            movieDetailResponse = moviePublicService.getMovieBySlug(movieResponse.slug());
        } catch (AppException appException) {
            return "Không lấy được thông tin phim \"" + movieResponse.title() + "\".";
        }
        session(toolContext).addCard(new AiMovieCardResponse(movieResponse));
        List<String> otherTitles = matchedMovieResponses.stream().skip(1).map(MovieResponse::title).toList();
        return describeMovie(movieDetailResponse, otherTitles);
    }

    @Tool(name = "suggestSeats", description = """
            Gợi ý ghế còn trống cho một suất chiếu bằng thuật toán chọn ghế của rạp: các ghế liền nhau cùng hàng, \
            không chừa lại một ghế trống lẻ, ưu tiên theo vùng khách muốn. Cần showtimeId lấy từ searchShowtimes. \
            Công cụ chỉ gợi ý, không giữ ghế.""")
    public String suggestSeats(
            @ToolParam(description = "showtimeId của suất chiếu, lấy từ kết quả searchShowtimes.") Long showtimeId,
            @ToolParam(description = "Số ghế cần, từ 1 đến 8. Ghế đôi SWEETBOX tính là 1 ghế cho 2 người.")
            Integer quantity,
            @ToolParam(required = false, description = """
                    Loại ghế: STANDARD là ghế thường, VIP là ghế VIP, SWEETBOX là ghế đôi. \
                    Bỏ trống thì gợi ý ghế đơn thường hoặc VIP.""")
            String seatType,
            @ToolParam(required = false, description = """
                    Vùng ưu tiên: CENTER là giữa rạp, FRONT là gần màn hình, BACK là hàng phía sau, \
                    AISLE là cạnh lối đi. Mặc định CENTER.""")
            String preference,
            ToolContext toolContext) {
        if (showtimeId == null) {
            return "Cần showtimeId. Hãy gọi searchShowtimes để lấy suất chiếu trước.";
        }
        if (quantity == null) {
            return "Cần biết khách muốn bao nhiêu ghế.";
        }
        SeatSuggestionResponse seatSuggestionResponse;
        try {
            seatSuggestionResponse = seatSuggestionService.suggestSeats(
                    showtimeId, quantity, seatType, SeatZonePreference.fromText(preference));
        } catch (AppException appException) {
            return "Không gợi ý được ghế: " + appException.getMessage() + ".";
        }
        Map<String, String> seatTypeNames = cinemaPublicService.findSeatTypes().stream()
                .collect(Collectors.toMap(SeatTypeResponse::code, SeatTypeResponse::name,
                        (firstSeatTypeName, secondSeatTypeName) -> firstSeatTypeName));
        StringBuilder stringBuilder = new StringBuilder()
                .append("Suất showtimeId=").append(seatSuggestionResponse.showtimeId()).append(": phim ")
                .append(seatSuggestionResponse.movieTitle()).append(", ").append(seatSuggestionResponse.cinemaName())
                .append(", ").append(seatSuggestionResponse.hallName()).append(", ")
                .append(formatStart(seatSuggestionResponse.startTime())).append(".\n");
        String seatTypeName = seatSuggestionResponse.seatTypeCode() == null
                ? "ghế đơn"
                : seatTypeNames.getOrDefault(seatSuggestionResponse.seatTypeCode(), seatSuggestionResponse.seatTypeCode());
        if (seatSuggestionResponse.options().isEmpty()) {
            return stringBuilder
                    .append("Không còn ").append(seatSuggestionResponse.quantity()).append(" ghế liền nhau loại ")
                    .append(seatTypeName).append(" phù hợp. Số ghế trống loại này: ")
                    .append(seatSuggestionResponse.availableSeatCount()).append(". Phòng có các loại ghế: ")
                    .append(joinNames(seatSuggestionResponse.hallSeatTypeCodes().stream()
                            .map(seatTypeCode -> seatTypeNames.getOrDefault(seatTypeCode, seatTypeCode))
                            .toList()))
                    .append(". Có thể gợi ý khách giảm số ghế, đổi loại ghế hoặc chọn suất khác.")
                    .toString();
        }
        session(toolContext).addCard(new AiSeatSuggestionCardResponse(seatSuggestionResponse));
        stringBuilder.append("Ưu tiên: ").append(seatSuggestionResponse.preference().getLabel())
                .append(". Khách đang thấy thẻ gợi ý ghế bấm được để mở sơ đồ ghế với các ghế này được đánh dấu.\n");
        List<SeatSuggestionOptionResponse> seatSuggestionOptionResponses = seatSuggestionResponse.options();
        for (int i = 0; i < seatSuggestionOptionResponses.size(); i++) {
            SeatSuggestionOptionResponse seatSuggestionOptionResponse = seatSuggestionOptionResponses.get(i);
            stringBuilder.append("Phương án ").append(i + 1).append(": ")
                    .append(seatSuggestionOptionResponse.seats().stream()
                            .map(suggestedSeatResponse -> suggestedSeatResponse.row() + suggestedSeatResponse.number())
                            .collect(Collectors.joining(", ")))
                    .append(", ")
                    .append(seatSuggestionOptionResponse.seats().stream()
                            .map(SuggestedSeatResponse::type)
                            .distinct()
                            .map(seatTypeCode -> seatTypeNames.getOrDefault(seatTypeCode, seatTypeCode))
                            .collect(Collectors.joining(" và ")))
                    .append(", tổng ").append(VndFormatter.format(seatSuggestionOptionResponse.totalPrice()))
                    .append(seatSuggestionOptionResponse.nearAisle() ? ", cạnh lối đi" : "")
                    .append(".\n");
        }
        return stringBuilder.toString().strip();
    }

    private List<AiShowtimeGroupResponse> findShowtimeGroups(
            List<CinemaResponse> cinemaResponses,
            LocalDate showDate,
            Set<Long> movieIds,
            LocalTime fromLocalTime,
            LocalTime toLocalTime) {
        Long onlyMovieId = movieIds != null && movieIds.size() == 1 ? movieIds.iterator().next() : null;
        List<AiShowtimeGroupResponse> aiShowtimeGroupResponses = new ArrayList<>();
        for (CinemaResponse cinemaResponse : cinemaResponses.stream().limit(MAX_CINEMAS).toList()) {
            List<PublicMovieShowtimesResponse> publicMovieShowtimesResponses;
            try {
                publicMovieShowtimesResponses = showtimePublicService.findShowtimes(cinemaResponse.id(), showDate, onlyMovieId);
            } catch (AppException appException) {
                continue;
            }
            for (PublicMovieShowtimesResponse publicMovieShowtimesResponse : publicMovieShowtimesResponses) {
                if (movieIds != null && !movieIds.contains(publicMovieShowtimesResponse.movieId())) {
                    continue;
                }
                List<PublicShowtimeResponse> publicShowtimeResponses = publicMovieShowtimesResponse.showtimes().stream()
                        .filter(publicShowtimeResponse -> isWithin(publicShowtimeResponse.startTime(), fromLocalTime,
                                toLocalTime))
                        .toList();
                if (!publicShowtimeResponses.isEmpty()) {
                    aiShowtimeGroupResponses.add(new AiShowtimeGroupResponse(
                            cinemaResponse.id(),
                            cinemaResponse.name(),
                            cinemaResponse.slug(),
                            publicMovieShowtimesResponse.movieId(),
                            publicMovieShowtimesResponse.movieSlug(),
                            publicMovieShowtimesResponse.title(),
                            publicMovieShowtimesResponse.posterUrl(),
                            publicMovieShowtimesResponse.rated(),
                            publicMovieShowtimesResponse.durationMinutes(),
                            publicShowtimeResponses));
                }
            }
        }
        return aiShowtimeGroupResponses;
    }

    private List<MovieResponse> findPublicMovies(List<MovieStatus> movieStatuses) {
        Set<Long> seenMovieIds = new LinkedHashSet<>();
        List<MovieResponse> movieResponses = new ArrayList<>();
        for (MovieStatus movieStatus : movieStatuses) {
            PageResponse<MovieResponse> moviePageResponse =
                    moviePublicService.searchMovies(null, null, movieStatus, null, 0, PUBLIC_MOVIE_PAGE_SIZE);
            moviePageResponse.content().stream()
                    .filter(movieResponse -> !movieResponse.deleted() && seenMovieIds.add(movieResponse.id()))
                    .forEach(movieResponses::add);
        }
        return movieResponses;
    }

    private static boolean matchesMovie(String movieKeyword, MovieResponse movieResponse) {
        return SearchKeyword.matches(movieKeyword, movieResponse.title(), movieResponse.originalTitle(), movieResponse.slug());
    }

    private static boolean isExactMovieMatch(String keywordText, MovieResponse movieResponse) {
        return keywordText.equals(SearchKeyword.toSearchText(movieResponse.title()))
                || keywordText.equals(SearchKeyword.toSearchText(movieResponse.originalTitle()));
    }

    private static boolean isWithin(Instant startTime, LocalTime fromLocalTime, LocalTime toLocalTime) {
        LocalTime startLocalTime = BusinessZone.toLocalTime(startTime);
        return (fromLocalTime == null || !startLocalTime.isBefore(fromLocalTime))
                && (toLocalTime == null || !startLocalTime.isAfter(toLocalTime));
    }

    private static AiShowtimeGroupResponse limitShowtimes(AiShowtimeGroupResponse aiShowtimeGroupResponse) {
        if (aiShowtimeGroupResponse.showtimes().size() <= MAX_SHOWTIMES_PER_GROUP) {
            return aiShowtimeGroupResponse;
        }
        return new AiShowtimeGroupResponse(
                aiShowtimeGroupResponse.cinemaId(),
                aiShowtimeGroupResponse.cinemaName(),
                aiShowtimeGroupResponse.cinemaSlug(),
                aiShowtimeGroupResponse.movieId(),
                aiShowtimeGroupResponse.movieSlug(),
                aiShowtimeGroupResponse.movieTitle(),
                aiShowtimeGroupResponse.posterUrl(),
                aiShowtimeGroupResponse.rated(),
                aiShowtimeGroupResponse.durationMinutes(),
                aiShowtimeGroupResponse.showtimes().subList(0, MAX_SHOWTIMES_PER_GROUP));
    }

    private static int countShowtimes(List<AiShowtimeGroupResponse> aiShowtimeGroupResponses) {
        return aiShowtimeGroupResponses.stream()
                .mapToInt(aiShowtimeGroupResponse -> aiShowtimeGroupResponse.showtimes().size())
                .sum();
    }

    private static String describeFilters(
            String movieKeyword, String cinemaKeyword, LocalTime fromLocalTime, LocalTime toLocalTime) {
        StringBuilder stringBuilder = new StringBuilder();
        if (!SearchKeyword.isBlank(movieKeyword)) {
            stringBuilder.append(", phim \"").append(movieKeyword.strip()).append('"');
        }
        if (!SearchKeyword.isBlank(cinemaKeyword)) {
            stringBuilder.append(", rạp \"").append(cinemaKeyword.strip()).append('"');
        }
        if (fromLocalTime != null) {
            stringBuilder.append(", bắt đầu từ ").append(fromLocalTime.format(TIME_FORMATTER));
        }
        if (toLocalTime != null) {
            stringBuilder.append(", bắt đầu trước ").append(toLocalTime.format(TIME_FORMATTER));
        }
        return stringBuilder.toString();
    }

    private static String describeShowtimes(
            LocalDate showDate,
            String filterDescription,
            List<AiShowtimeGroupResponse> aiShowtimeGroupResponses,
            int hiddenShowtimeCount) {
        StringBuilder stringBuilder = new StringBuilder()
                .append("Lịch chiếu ngày ").append(showDate.format(DATE_FORMATTER)).append(filterDescription)
                .append(", giờ Việt Nam. Khách đang thấy thẻ lịch chiếu bấm được, chỉ cần tóm tắt ngắn.\n");
        for (AiShowtimeGroupResponse aiShowtimeGroupResponse : aiShowtimeGroupResponses) {
            stringBuilder.append(aiShowtimeGroupResponse.cinemaName()).append(" - phim ")
                    .append(aiShowtimeGroupResponse.movieTitle()).append(", ")
                    .append(aiShowtimeGroupResponse.rated().getDescription()).append(", ")
                    .append(aiShowtimeGroupResponse.durationMinutes()).append(" phút:\n");
            for (PublicShowtimeResponse publicShowtimeResponse : aiShowtimeGroupResponse.showtimes()) {
                stringBuilder.append("- showtimeId=").append(publicShowtimeResponse.id()).append(": ")
                        .append(BusinessZone.toLocalTime(publicShowtimeResponse.startTime()).format(TIME_FORMATTER))
                        .append(", ").append(publicShowtimeResponse.hallName()).append(", ")
                        .append(publicShowtimeResponse.screenType().getCode()).append(", giá từ ")
                        .append(VndFormatter.format(publicShowtimeResponse.basePrice())).append('\n');
            }
        }
        if (hiddenShowtimeCount > 0) {
            stringBuilder.append("Còn ").append(hiddenShowtimeCount)
                    .append(" suất khác chưa hiển thị, có thể hỏi khách muốn lọc theo phim, rạp hoặc giờ.");
        }
        return stringBuilder.toString().strip();
    }

    private static String describeMovie(MovieDetailResponse movieDetailResponse, List<String> otherTitles) {
        StringBuilder stringBuilder = new StringBuilder()
                .append("Phim: ").append(movieDetailResponse.title());
        if (movieDetailResponse.originalTitle() != null && !movieDetailResponse.originalTitle().isBlank()) {
            stringBuilder.append(", tên gốc ").append(movieDetailResponse.originalTitle());
        }
        stringBuilder.append(".\nTrạng thái: ").append(statusLabel(movieDetailResponse.status()))
                .append(". Khởi chiếu ").append(movieDetailResponse.releaseDate().format(DATE_FORMATTER));
        if (movieDetailResponse.endDate() != null) {
            stringBuilder.append(", dự kiến ngừng chiếu ").append(movieDetailResponse.endDate().format(DATE_FORMATTER));
        }
        stringBuilder.append(".\nThời lượng: ").append(movieDetailResponse.durationMinutes()).append(" phút. Phân loại: ")
                .append(movieDetailResponse.rated().getDescription()).append(".\n");
        if (!movieDetailResponse.genres().isEmpty()) {
            stringBuilder.append("Thể loại: ")
                    .append(movieDetailResponse.genres().stream().map(GenreResponse::name).collect(Collectors.joining(", ")))
                    .append(".\n");
        }
        appendCast(stringBuilder, "Đạo diễn", movieDetailResponse.casts(), CastRoleType.DIRECTOR);
        appendCast(stringBuilder, "Diễn viên", movieDetailResponse.casts(), CastRoleType.ACTOR);
        if (movieDetailResponse.description() != null && !movieDetailResponse.description().isBlank()) {
            stringBuilder.append("Nội dung: ").append(truncate(movieDetailResponse.description().strip())).append('\n');
        }
        if (!otherTitles.isEmpty()) {
            stringBuilder.append("Phim khác cũng khớp từ khóa: ").append(joinNames(otherTitles)).append(".\n");
        }
        stringBuilder.append("Khách đang thấy thẻ phim bấm được để mở trang phim và đặt vé.");
        return stringBuilder.toString();
    }

    private static void appendCast(
            StringBuilder stringBuilder, String label, List<MovieCastResponse> movieCastResponses, CastRoleType castRoleType) {
        List<String> personNames = movieCastResponses.stream()
                .filter(movieCastResponse -> movieCastResponse.roleType() == castRoleType)
                .map(MovieCastResponse::personName)
                .limit(MAX_LISTED_ACTORS)
                .toList();
        if (!personNames.isEmpty()) {
            stringBuilder.append(label).append(": ").append(String.join(", ", personNames)).append(".\n");
        }
    }

    private static String statusLabel(MovieStatus movieStatus) {
        return switch (movieStatus) {
            case NOW_SHOWING -> "Đang chiếu";
            case COMING_SOON -> "Sắp chiếu";
            case ENDED -> "Ngừng chiếu";
            case DRAFT -> "Chưa công bố";
        };
    }

    private static String truncate(String text) {
        return text.length() <= MAX_DESCRIPTION_LENGTH ? text : text.substring(0, MAX_DESCRIPTION_LENGTH).strip() + "...";
    }

    private static String joinNames(List<String> names) {
        if (names.isEmpty()) {
            return "chưa có";
        }
        String joinedNames = names.stream().limit(MAX_LISTED_NAMES).collect(Collectors.joining(", "));
        return names.size() > MAX_LISTED_NAMES ? joinedNames + " và " + (names.size() - MAX_LISTED_NAMES) + " mục khác"
                : joinedNames;
    }

    private static String formatStart(Instant startTime) {
        return BusinessZone.toLocalTime(startTime).format(TIME_FORMATTER) + " ngày "
                + BusinessZone.toLocalDate(startTime).format(DATE_FORMATTER);
    }

    private static boolean isBlank(String text) {
        return text == null || text.isBlank();
    }

    private static AiToolSession session(ToolContext toolContext) {
        Object aiToolSession = toolContext == null ? null : toolContext.getContext().get(SESSION_KEY);
        return aiToolSession instanceof AiToolSession foundAiToolSession ? foundAiToolSession : new AiToolSession();
    }

    private LocalDate today() {
        return LocalDate.now(clock.withZone(BusinessZone.VIETNAM));
    }
}

package com.cinema.modules.movie.service;

import com.cinema.common.exception.AppException;
import com.cinema.modules.movie.dto.request.MovieCastRequest;
import com.cinema.modules.movie.dto.request.MovieRequest;
import com.cinema.modules.movie.dto.request.PersonRequest;
import com.cinema.modules.movie.dto.response.GenreResponse;
import com.cinema.modules.movie.dto.response.MovieDetailResponse;
import com.cinema.modules.movie.dto.response.MovieImportReportResponse;
import com.cinema.modules.movie.dto.response.MovieImportRowResponse;
import com.cinema.modules.movie.entity.Genre;
import com.cinema.modules.movie.entity.Movie;
import com.cinema.modules.movie.entity.Person;
import com.cinema.modules.movie.enums.MovieCastColumn;
import com.cinema.modules.movie.enums.MovieImportColumn;
import com.cinema.common.excel.ImportRowStatus;
import com.cinema.common.excel.SheetChanges;
import com.cinema.modules.movie.model.MovieCastPlan;
import com.cinema.modules.movie.model.MovieImportCastResolution;
import com.cinema.modules.movie.model.MovieImportContent;
import com.cinema.modules.movie.model.MovieImportSheetRow;
import com.cinema.modules.movie.model.ParsedMovieImportRow;
import com.cinema.modules.movie.model.PlannedMovieCast;
import com.cinema.modules.movie.repository.PersonRepository;
import com.cinema.modules.movie.repository.GenreRepository;
import com.cinema.modules.movie.repository.MovieRepository;
import com.cinema.modules.movie.service.interfaces.IMovieAdminService;
import com.cinema.modules.movie.service.interfaces.IMovieImportService;
import com.cinema.modules.movie.service.interfaces.IPersonAdminService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class MovieImportService implements IMovieImportService {

    private static final String UNCHANGED_REASON = "Đã có phim này, dữ liệu không đổi";
    private static final String UPDATE_NOT_REQUESTED_REASON = "Đã có, chưa chọn cập nhật";

    private final MovieImportWorkbook movieImportWorkbook;
    private final MovieImportRowParser movieImportRowParser;
    private final MovieSlugResolver movieSlugResolver;
    private final MovieRepository movieRepository;
    private final GenreRepository genreRepository;
    private final IMovieAdminService movieAdminService;
    private final MovieImportCastResolver movieImportCastResolver;
    private final PersonRepository personRepository;
    private final IPersonAdminService personAdminService;

    @Override
    public byte[] buildTemplate() {
        return movieImportWorkbook.writeTemplate(findGenreNames(), findPersonNames(findPersons()));
    }

    @Override
    public MovieImportReportResponse previewImport(byte[] content) {
        Analysis analysis = analyze(movieImportWorkbook.read(content));
        return toReport(analysis.analyzedRows(), analysis);
    }

    @Override
    public MovieImportReportResponse importMovies(byte[] content, boolean updateExisting) {
        Analysis analysis = analyze(movieImportWorkbook.read(content));
        Map<String, Long> createdPersonIds = new HashMap<>();
        return toReport(
                analysis.analyzedRows().stream()
                        .map(analyzedRow -> applyRow(analyzedRow, createdPersonIds, updateExisting))
                        .toList(),
                analysis);
    }

    @Override
    public byte[] exportRows(byte[] content, Collection<Integer> rowNumbers) {
        MovieImportContent movieImportContent = movieImportWorkbook.read(content);
        Map<Integer, List<String>> errorsByRowNumber = analyze(movieImportContent).analyzedRows().stream()
                .collect(Collectors.toMap(
                        analyzedRow -> analyzedRow.movieImportSheetRow().rowNumber(), AnalyzedRow::errors));
        List<MovieImportSheetRow> movieImportSheetRows = movieImportContent.movieRows().stream()
                .filter(movieImportSheetRow -> rowNumbers.contains(movieImportSheetRow.rowNumber()))
                .toList();
        Set<String> exportedTitles = movieImportSheetRows.stream()
                .map(movieImportSheetRow -> MovieImportCastResolver.normalizeName(
                        movieImportSheetRow.value(MovieImportColumn.TITLE)))
                .collect(Collectors.toSet());
        return movieImportWorkbook.writeRejectedRows(
                new MovieImportContent(
                        movieImportSheetRows,
                        movieImportContent.castRows().stream()
                                .filter(movieImportCastRow -> exportedTitles.contains(MovieImportCastResolver
                                        .normalizeName(movieImportCastRow.value(MovieCastColumn.MOVIE_TITLE))))
                                .toList()),
                errorsByRowNumber,
                findGenreNames(),
                findPersonNames(findPersons()));
    }

    private static MovieImportReportResponse toReport(List<AnalyzedRow> analyzedRows, Analysis analysis) {
        return MovieImportReportResponse.of(
                analyzedRows.stream().map(AnalyzedRow::toResponse).toList(), analysis.unmatchedCastErrors());
    }

    private List<String> findGenreNames() {
        return genreRepository.findAllByOrderByNameAsc().stream().map(Genre::getName).toList();
    }

    private List<Person> findPersons() {
        return personRepository.findAll(Sort.by("name", "id"));
    }

    private static List<String> findPersonNames(List<Person> persons) {
        return persons.stream().map(Person::getName).distinct().toList();
    }

    private Analysis analyze(MovieImportContent movieImportContent) {
        List<Genre> genres = genreRepository.findAllByOrderByNameAsc();
        MovieImportCastResolution movieImportCastResolution =
                movieImportCastResolver.resolve(movieImportContent, findPersons());
        Map<String, Integer> rowNumbersBySlug = new HashMap<>();
        List<AnalyzedRow> analyzedRows = new ArrayList<>();
        for (MovieImportSheetRow movieImportSheetRow : movieImportContent.movieRows()) {
            analyzedRows.add(analyzeRow(
                    movieImportSheetRow,
                    genres,
                    movieImportCastResolution.planFor(movieImportSheetRow.rowNumber()),
                    rowNumbersBySlug));
        }
        return new Analysis(analyzedRows, movieImportCastResolution.unmatchedErrors());
    }

    private AnalyzedRow analyzeRow(
            MovieImportSheetRow movieImportSheetRow,
            List<Genre> genres,
            MovieCastPlan movieCastPlan,
            Map<String, Integer> rowNumbersBySlug) {
        ParsedMovieImportRow parsedMovieImportRow = movieImportRowParser.parse(movieImportSheetRow, genres);
        MovieRequest movieRequest = parsedMovieImportRow.movieRequest();
        boolean hasRequestedSlug = !movieRequest.slug().isEmpty();
        List<String> errors = new ArrayList<>(parsedMovieImportRow.errors());
        errors.addAll(movieCastPlan.errors());
        Movie existingMovie = errors.isEmpty() ? findExistingMovie(movieRequest) : null;
        String slug;
        if (existingMovie != null) {
            slug = existingMovie.getSlug();
        } else if (hasRequestedSlug || movieRequest.title().isEmpty()) {
            slug = movieRequest.slug();
        } else {
            slug = movieSlugResolver.proposeSlug(movieRequest.title());
        }
        AnalyzedRow analyzedRow = new AnalyzedRow(
                movieImportSheetRow,
                parsedMovieImportRow,
                movieCastPlan,
                slug,
                null,
                ImportRowStatus.VALID,
                errors);
        if (!errors.isEmpty()) {
            return analyzedRow.withOutcome(ImportRowStatus.ERROR, errors);
        }
        Integer firstRowNumber = rowNumbersBySlug.putIfAbsent(slug, movieImportSheetRow.rowNumber());
        if (firstRowNumber != null) {
            return analyzedRow.withOutcome(
                    ImportRowStatus.DUPLICATE, List.of("Trùng phim với dòng " + firstRowNumber));
        }
        if (existingMovie != null) {
            return analyzeExistingMovie(analyzedRow.withExistingMovie(
                    movieAdminService.getMovie(existingMovie.getId())));
        }
        if (movieRepository.existsBySlugAndDeletedFalse(slug)) {
            return analyzedRow.withOutcome(
                    ImportRowStatus.DUPLICATE, List.of("Đã có phim dùng đường dẫn " + slug));
        }
        if (!hasRequestedSlug && movieRepository.existsByTitleIgnoreCaseAndDeletedFalse(movieRequest.title())) {
            return analyzedRow.withOutcome(ImportRowStatus.DUPLICATE, List.of("Đã có phim trùng tên"));
        }
        return analyzedRow;
    }

    private Movie findExistingMovie(MovieRequest movieRequest) {
        if (!movieRequest.slug().isEmpty()) {
            return movieRepository.findWithGenresBySlugAndDeleted(movieRequest.slug(), false).orElse(null);
        }
        List<Movie> movies = movieRepository.findByTitleIgnoreCaseAndDeletedFalse(movieRequest.title());
        return movies.size() == 1 ? movies.getFirst() : null;
    }

    private static AnalyzedRow analyzeExistingMovie(AnalyzedRow analyzedRow) {
        MovieDetailResponse movieDetailResponse = analyzedRow.existingMovieDetailResponse();
        MovieRequest movieRequest = analyzedRow.toUpdateRequest(List.of());
        if (movieRequest.endDate() != null && movieRequest.endDate().isBefore(movieRequest.releaseDate())) {
            return analyzedRow.withOutcome(
                    ImportRowStatus.ERROR,
                    List.of("Ngày kết thúc chiếu phải sau hoặc bằng ngày khởi chiếu"));
        }
        SheetChanges sheetChanges = new SheetChanges()
                .addText("Tên phim", movieDetailResponse.title(), movieRequest.title())
                .addText("Tên gốc", movieDetailResponse.originalTitle(), movieRequest.originalTitle())
                .addValue("Thời lượng", movieDetailResponse.durationMinutes(), movieRequest.durationMinutes())
                .addValue("Ngày khởi chiếu", movieDetailResponse.releaseDate(), movieRequest.releaseDate())
                .addValue("Ngày kết thúc", movieDetailResponse.endDate(), movieRequest.endDate())
                .addValue("Nhãn độ tuổi", movieDetailResponse.rated(), movieRequest.rated())
                .addValue("Trạng thái", movieDetailResponse.status(), movieRequest.status())
                .addValue("Thể loại",
                        movieDetailResponse.genres().stream().map(GenreResponse::id).collect(Collectors.toSet()),
                        new HashSet<>(movieRequest.genreIds()))
                .addText("Mô tả", movieDetailResponse.description(), movieRequest.description())
                .addText("Poster", movieDetailResponse.posterUrl(), movieRequest.posterUrl())
                .addText("Banner", movieDetailResponse.bannerUrl(), movieRequest.bannerUrl())
                .addText("Trailer", movieDetailResponse.trailerUrl(), movieRequest.trailerUrl())
                .add("Đạo diễn và diễn viên", isCastChanged(movieDetailResponse, analyzedRow.movieCastPlan()));
        return sheetChanges.isEmpty()
                ? analyzedRow.withOutcome(ImportRowStatus.DUPLICATE, List.of(UNCHANGED_REASON))
                : analyzedRow.withOutcome(ImportRowStatus.UPDATABLE, List.of(sheetChanges.summary()));
    }

    private static boolean isCastChanged(MovieDetailResponse movieDetailResponse, MovieCastPlan movieCastPlan) {
        if (movieCastPlan.plannedMovieCasts().isEmpty()) {
            return false;
        }
        Set<PlannedMovieCast> existingCasts = movieDetailResponse.casts().stream()
                .map(movieCastResponse -> new PlannedMovieCast(
                        movieCastResponse.personId(),
                        null,
                        movieCastResponse.roleType(),
                        movieCastResponse.characterName()))
                .collect(Collectors.toSet());
        Set<PlannedMovieCast> requestedCasts = movieCastPlan.plannedMovieCasts().stream()
                .map(plannedMovieCast -> new PlannedMovieCast(
                        plannedMovieCast.personId(),
                        null,
                        plannedMovieCast.roleType(),
                        plannedMovieCast.characterName()))
                .collect(Collectors.toSet());
        return !existingCasts.equals(requestedCasts);
    }

    private AnalyzedRow applyRow(
            AnalyzedRow analyzedRow, Map<String, Long> createdPersonIds, boolean updateExisting) {
        if (analyzedRow.importRowStatus() == ImportRowStatus.UPDATABLE && !updateExisting) {
            return analyzedRow.withOutcome(ImportRowStatus.DUPLICATE, List.of(UPDATE_NOT_REQUESTED_REASON));
        }
        try {
            if (analyzedRow.importRowStatus() == ImportRowStatus.VALID) {
                movieAdminService.createMovie(
                        analyzedRow.toMovieRequest(toCastRequests(analyzedRow, createdPersonIds)));
                return analyzedRow.withOutcome(ImportRowStatus.CREATED, List.of());
            }
            if (analyzedRow.importRowStatus() == ImportRowStatus.UPDATABLE) {
                movieAdminService.updateMovie(
                        analyzedRow.existingMovieDetailResponse().id(),
                        analyzedRow.toUpdateRequest(toCastRequests(analyzedRow, createdPersonIds)));
                return analyzedRow.withOutcome(ImportRowStatus.UPDATED, analyzedRow.errors());
            }
        } catch (AppException appException) {
            return analyzedRow.withOutcome(ImportRowStatus.ERROR, List.of(appException.getMessage()));
        }
        return analyzedRow;
    }

    private List<MovieCastRequest> toCastRequests(AnalyzedRow analyzedRow, Map<String, Long> createdPersonIds) {
        List<PlannedMovieCast> plannedMovieCasts = analyzedRow.movieCastPlan().plannedMovieCasts();
        if (plannedMovieCasts.isEmpty() && analyzedRow.existingMovieDetailResponse() != null) {
            return analyzedRow.existingMovieDetailResponse().casts().stream()
                    .map(movieCastResponse -> new MovieCastRequest(
                            movieCastResponse.personId(),
                            movieCastResponse.roleType(),
                            movieCastResponse.characterName()))
                    .toList();
        }
        return plannedMovieCasts.stream()
                .map(plannedMovieCast -> new MovieCastRequest(
                        resolvePersonId(plannedMovieCast, createdPersonIds),
                        plannedMovieCast.roleType(),
                        plannedMovieCast.characterName()))
                .toList();
    }

    private Long resolvePersonId(PlannedMovieCast plannedMovieCast, Map<String, Long> createdPersonIds) {
        if (plannedMovieCast.personId() != null) {
            return plannedMovieCast.personId();
        }
        return createdPersonIds.computeIfAbsent(
                MovieImportCastResolver.normalizeName(plannedMovieCast.personName()),
                key -> personAdminService
                        .createPerson(new PersonRequest(plannedMovieCast.personName(), null, null))
                        .id());
    }

    private record Analysis(List<AnalyzedRow> analyzedRows, List<String> unmatchedCastErrors) {
    }

    private record AnalyzedRow(
            MovieImportSheetRow movieImportSheetRow,
            ParsedMovieImportRow parsedMovieImportRow,
            MovieCastPlan movieCastPlan,
            String slug,
            MovieDetailResponse existingMovieDetailResponse,
            ImportRowStatus importRowStatus,
            List<String> errors) {

        AnalyzedRow withOutcome(ImportRowStatus nextImportRowStatus, List<String> nextErrors) {
            return new AnalyzedRow(
                    movieImportSheetRow,
                    parsedMovieImportRow,
                    movieCastPlan,
                    slug,
                    existingMovieDetailResponse,
                    nextImportRowStatus,
                    nextErrors);
        }

        AnalyzedRow withExistingMovie(MovieDetailResponse movieDetailResponse) {
            return new AnalyzedRow(
                    movieImportSheetRow,
                    parsedMovieImportRow,
                    movieCastPlan,
                    slug,
                    movieDetailResponse,
                    importRowStatus,
                    errors);
        }

        MovieRequest toUpdateRequest(List<MovieCastRequest> movieCastRequests) {
            MovieRequest movieRequest = parsedMovieImportRow.movieRequest();
            MovieDetailResponse movieDetailResponse = existingMovieDetailResponse;
            boolean hasGenres = !movieRequest.genreIds().isEmpty();
            boolean hasStatus = !movieImportSheetRow.value(MovieImportColumn.STATUS).isEmpty();
            return new MovieRequest(
                    movieRequest.slug().isEmpty() ? movieDetailResponse.title() : movieRequest.title(),
                    slug,
                    keepWhenBlank(movieRequest.originalTitle(), movieDetailResponse.originalTitle()),
                    movieRequest.durationMinutes(),
                    movieRequest.releaseDate(),
                    movieRequest.endDate() == null ? movieDetailResponse.endDate() : movieRequest.endDate(),
                    movieRequest.rated(),
                    keepWhenBlank(movieRequest.posterUrl(), movieDetailResponse.posterUrl()),
                    keepWhenBlank(movieRequest.bannerUrl(), movieDetailResponse.bannerUrl()),
                    keepWhenBlank(movieRequest.trailerUrl(), movieDetailResponse.trailerUrl()),
                    keepWhenBlank(movieRequest.description(), movieDetailResponse.description()),
                    hasStatus ? movieRequest.status() : movieDetailResponse.status(),
                    hasGenres
                            ? movieRequest.genreIds()
                            : movieDetailResponse.genres().stream().map(GenreResponse::id).toList(),
                    movieCastRequests);
        }

        private static String keepWhenBlank(String requestedValue, String existingValue) {
            return requestedValue.isEmpty() ? existingValue : requestedValue;
        }

        MovieRequest toMovieRequest(List<MovieCastRequest> movieCastRequests) {
            MovieRequest movieRequest = parsedMovieImportRow.movieRequest();
            return new MovieRequest(
                    movieRequest.title(),
                    slug,
                    movieRequest.originalTitle(),
                    movieRequest.durationMinutes(),
                    movieRequest.releaseDate(),
                    movieRequest.endDate(),
                    movieRequest.rated(),
                    movieRequest.posterUrl(),
                    movieRequest.bannerUrl(),
                    movieRequest.trailerUrl(),
                    movieRequest.description(),
                    movieRequest.status(),
                    movieRequest.genreIds(),
                    movieCastRequests);
        }

        MovieImportRowResponse toResponse() {
            MovieRequest movieRequest = parsedMovieImportRow.movieRequest();
            return new MovieImportRowResponse(
                    movieImportSheetRow.rowNumber(),
                    movieRequest.title(),
                    slug,
                    movieRequest.durationMinutes(),
                    movieRequest.releaseDate(),
                    movieRequest.rated(),
                    movieRequest.status(),
                    parsedMovieImportRow.genreNames(),
                    movieCastPlan.plannedMovieCasts().size(),
                    movieCastPlan.newPersonNames(),
                    importRowStatus,
                    errors);
        }
    }
}

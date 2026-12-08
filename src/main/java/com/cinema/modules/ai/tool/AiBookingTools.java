package com.cinema.modules.ai.tool;

import com.cinema.common.exception.AppException;
import com.cinema.common.util.VndFormatter;
import com.cinema.modules.ai.dto.response.AiMyTicketsCardResponse;
import com.cinema.modules.ai.dto.response.AiSeatHoldProposalCardResponse;
import com.cinema.modules.ai.dto.response.AiTicketSummaryResponse;
import com.cinema.modules.booking.dto.response.BookingDetailResponse;
import com.cinema.modules.booking.dto.response.BookingSeatResponse;
import com.cinema.modules.booking.dto.response.BookingShowtimeResponse;
import com.cinema.modules.booking.dto.response.BookingTicketResponse;
import com.cinema.modules.booking.dto.response.SeatHoldProposalResponse;
import com.cinema.modules.booking.dto.response.SuggestedSeatResponse;
import com.cinema.modules.booking.enums.BookingStatus;
import com.cinema.modules.booking.service.interfaces.IBookingDetailService;
import com.cinema.modules.booking.service.interfaces.ISeatSuggestionService;
import lombok.RequiredArgsConstructor;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Collectors;

@Component
@RequiredArgsConstructor
public class AiBookingTools {

    static final int MAX_UPCOMING_BOOKINGS = 5;

    private final ISeatSuggestionService seatSuggestionService;
    private final IBookingDetailService bookingDetailService;
    private final Clock clock;

    @Tool(name = "proposeSeatHold", description = """
            Tạo thẻ đề xuất giữ đúng các ghế khách đã chốt cho một suất chiếu, ví dụ sau khi khách chọn một phương án \
            từ suggestSeats hoặc tự nói tên ghế. Công cụ chỉ kiểm tra ghế còn trống và không để trống ghế lẻ rồi tạo thẻ. \
            Ghế chưa được giữ cho đến khi khách tự bấm xác nhận trên thẻ.""")
    public String proposeSeatHold(
            @ToolParam(description = "showtimeId của suất chiếu, lấy từ searchShowtimes hoặc suggestSeats.")
            Long showtimeId,
            @ToolParam(description = "Nhãn các ghế khách chốt, ví dụ [\"E5\", \"E6\"]. Tối đa 8 ghế.")
            List<String> seatLabels,
            ToolContext toolContext) {
        if (showtimeId == null) {
            return "Cần showtimeId. Hãy gọi searchShowtimes để lấy suất chiếu trước.";
        }
        SeatHoldProposalResponse seatHoldProposalResponse;
        try {
            seatHoldProposalResponse = seatSuggestionService.proposeSeatHold(showtimeId, seatLabels);
        } catch (AppException appException) {
            return "Không tạo được đề xuất giữ ghế: " + appException.getMessage()
                    + ". Có thể gọi suggestSeats để tìm ghế khác.";
        }
        AiToolSupport.session(toolContext).addCard(new AiSeatHoldProposalCardResponse(seatHoldProposalResponse));
        String seatLabelText = seatLabels(seatHoldProposalResponse.seats());
        StringBuilder stringBuilder = new StringBuilder()
                .append("Đã tạo thẻ đề xuất giữ ghế ").append(seatLabelText).append(" cho phim ")
                .append(seatHoldProposalResponse.movieTitle()).append(", ").append(seatHoldProposalResponse.cinemaName())
                .append(", ").append(seatHoldProposalResponse.hallName()).append(", ")
                .append(AiToolSupport.formatStart(seatHoldProposalResponse.startTime())).append(", tổng ")
                .append(VndFormatter.format(seatHoldProposalResponse.totalPrice()))
                .append(". Ghế CHƯA được giữ: khách cần bấm nút xác nhận trên thẻ, sau đó được chuyển vào luồng đặt vé")
                .append(" và có 10 phút để hoàn tất.");
        if (AiToolSupport.userId(toolContext) == null) {
            stringBuilder.append(" Khách chưa đăng nhập, khi bấm thẻ sẽ được yêu cầu đăng nhập trước.");
        }
        return stringBuilder.toString();
    }

    @Tool(name = "getMyTickets", description = """
            Tra vé đã mua cho các suất chưa kết thúc và đơn đang chờ thanh toán của chính khách đang trò chuyện. \
            Không cần tham số, hệ thống tự biết khách là ai.""")
    public String getMyTickets(ToolContext toolContext) {
        Long userId = AiToolSupport.userId(toolContext);
        if (userId == null) {
            return "Khách chưa đăng nhập nên không tra được vé. Hãy mời khách đăng nhập rồi hỏi lại.";
        }
        Instant now = Instant.now(clock);
        List<AiTicketSummaryResponse> aiTicketSummaryResponses = bookingDetailService.findMyBookings(userId).stream()
                .filter(bookingDetailResponse -> bookingDetailResponse.status() == BookingStatus.PAID
                        && bookingDetailResponse.showtime().endTime().isAfter(now))
                .sorted(Comparator.comparing(
                        (BookingDetailResponse bookingDetailResponse) -> bookingDetailResponse.showtime().startTime()))
                .limit(MAX_UPCOMING_BOOKINGS)
                .map(AiBookingTools::toTicketSummary)
                .toList();
        AiTicketSummaryResponse pendingAiTicketSummaryResponse = bookingDetailService.findPendingBooking(userId)
                .filter(bookingDetailResponse -> !bookingDetailResponse.seats().isEmpty())
                .map(AiBookingTools::toTicketSummary)
                .orElse(null);
        if (aiTicketSummaryResponses.isEmpty() && pendingAiTicketSummaryResponse == null) {
            return "Khách không có vé nào cho suất chiếu sắp tới và không có đơn đang chờ thanh toán. "
                    + "Vé của các suất đã chiếu xem trong mục Vé của tôi.";
        }
        AiToolSupport.session(toolContext)
                .addCard(new AiMyTicketsCardResponse(aiTicketSummaryResponses, pendingAiTicketSummaryResponse));
        StringBuilder stringBuilder = new StringBuilder()
                .append("Khách đang thấy thẻ vé của tôi, chỉ cần tóm tắt ngắn. Không đọc mã QR, khách mở mục Vé của tôi để lấy mã QR.\n");
        if (aiTicketSummaryResponses.isEmpty()) {
            stringBuilder.append("Không có vé đã thanh toán cho suất sắp tới.\n");
        }
        for (AiTicketSummaryResponse aiTicketSummaryResponse : aiTicketSummaryResponses) {
            stringBuilder.append("- Đơn ").append(aiTicketSummaryResponse.bookingCode()).append(": ");
            appendBookingLine(stringBuilder, aiTicketSummaryResponse);
            stringBuilder.append(", đã vào rạp ").append(aiTicketSummaryResponse.checkedInCount()).append(" trên ")
                    .append(aiTicketSummaryResponse.ticketCount()).append(" vé.\n");
        }
        if (pendingAiTicketSummaryResponse != null) {
            stringBuilder.append("Đơn đang chờ thanh toán: ");
            appendBookingLine(stringBuilder, pendingAiTicketSummaryResponse);
            if (pendingAiTicketSummaryResponse.expiresAt() != null) {
                stringBuilder.append(", giữ ghế đến ")
                        .append(AiToolSupport.formatStart(pendingAiTicketSummaryResponse.expiresAt()));
            }
            stringBuilder.append(". Khách bấm thẻ để tiếp tục thanh toán.\n");
        }
        stringBuilder.append("Chỉ liệt kê suất chưa kết thúc; vé cũ xem trong mục Vé của tôi.");
        return stringBuilder.toString();
    }

    private static void appendBookingLine(StringBuilder stringBuilder, AiTicketSummaryResponse aiTicketSummaryResponse) {
        stringBuilder.append("phim ").append(aiTicketSummaryResponse.movieTitle()).append(", ")
                .append(aiTicketSummaryResponse.cinemaName()).append(", ").append(aiTicketSummaryResponse.hallName())
                .append(", ").append(AiToolSupport.formatStart(aiTicketSummaryResponse.startTime())).append(", ghế ")
                .append(String.join(", ", aiTicketSummaryResponse.seatLabels()))
                .append(aiTicketSummaryResponse.hasFnb() ? ", có bắp nước" : "")
                .append(", ").append(VndFormatter.format(aiTicketSummaryResponse.finalAmount()));
    }

    private static AiTicketSummaryResponse toTicketSummary(BookingDetailResponse bookingDetailResponse) {
        BookingShowtimeResponse bookingShowtimeResponse = bookingDetailResponse.showtime();
        List<BookingTicketResponse> bookingTicketResponses =
                bookingDetailResponse.tickets() == null ? List.of() : bookingDetailResponse.tickets();
        return new AiTicketSummaryResponse(
                bookingDetailResponse.bookingCode(),
                bookingDetailResponse.status(),
                bookingShowtimeResponse.showtimeId(),
                bookingShowtimeResponse.movieSlug(),
                bookingShowtimeResponse.movieTitle(),
                bookingShowtimeResponse.posterUrl(),
                bookingShowtimeResponse.cinemaName(),
                bookingShowtimeResponse.hallName(),
                bookingShowtimeResponse.screenType(),
                bookingShowtimeResponse.startTime(),
                bookingDetailResponse.seats().stream().map(BookingSeatResponse::label).toList(),
                bookingDetailResponse.fnbLines() != null && !bookingDetailResponse.fnbLines().isEmpty(),
                bookingDetailResponse.finalAmount(),
                bookingTicketResponses.size(),
                (int) bookingTicketResponses.stream().filter(BookingTicketResponse::checkedIn).count(),
                bookingDetailResponse.expiresAt());
    }

    static String seatLabels(List<SuggestedSeatResponse> suggestedSeatResponses) {
        return suggestedSeatResponses.stream()
                .map(suggestedSeatResponse -> suggestedSeatResponse.row() + suggestedSeatResponse.number())
                .collect(Collectors.joining(", "));
    }
}

package com.bookstore.voucher;

import com.bookstore.common.exception.BadRequestException;
import com.bookstore.common.exception.NotFoundException;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Quản lý phân khúc khách hàng và gán thành viên (V46).
 *
 * <p>Hiện hỗ trợ phân khúc thủ công: admin tạo phân khúc rồi gán từng khách vào. Các phân
 * khúc tự sinh từ lịch sử mua ({@code build_mode = auto}) được seed sẵn ở V46 nhưng chưa
 * có job cập nhật — xem ghi chú ở {@link CustomerSegment}.
 */
@Service
public class VoucherSegmentService {

    private final CustomerSegmentRepository segmentRepository;
    private final CustomerSegmentMemberRepository memberRepository;

    public VoucherSegmentService(CustomerSegmentRepository segmentRepository,
                                 CustomerSegmentMemberRepository memberRepository) {
        this.segmentRepository = segmentRepository;
        this.memberRepository = memberRepository;
    }

    @Transactional(readOnly = true)
    public List<SegmentSummary> listSegments() {
        return segmentRepository.findAll().stream()
                .sorted(java.util.Comparator.comparing(CustomerSegment::getName))
                .map(segment -> new SegmentSummary(
                        segment.getId(),
                        segment.getName(),
                        segment.getDescription(),
                        segment.getColor(),
                        segment.getBuildMode(),
                        memberRepository.countByIdSegmentId(segment.getId())))
                .toList();
    }

    @Transactional
    public SegmentSummary create(SegmentRequest request) {
        String name = request.name().trim();
        if (segmentRepository.existsByNameIgnoreCase(name)) {
            throw new BadRequestException("Phân khúc đã tồn tại: " + name);
        }
        CustomerSegment segment = new CustomerSegment(
                name, request.description(), request.color(), "manual");
        CustomerSegment saved = segmentRepository.save(segment);
        return toSummary(saved);
    }

    /**
     * Sửa phân khúc.
     *
     * <p>Không cho đổi tên phân khúc {@code build_mode = auto}: {@link CustomerSegmentSyncService}
     * quyết định khách thuộc phân khúc nào bằng <b>chuỗi tên</b> ("Khách mới", "Khách mua lại",
     * "Hạng Vàng"…). Đổi tên phân khúc auto là đổi khóa — job đồng bộ không còn khớp tên nào
     * nữa nên nó gỡ hết thành viên khỏi phân khúc đó ở lần chạy kế tiếp.
     */
    @Transactional
    public SegmentSummary update(UUID segmentId, SegmentRequest request) {
        CustomerSegment segment = findSegment(segmentId);
        String name = request.name().trim();
        if (!segment.getName().equalsIgnoreCase(name)) {
            if (isAuto(segment)) {
                throw new BadRequestException(
                        "Không thể đổi tên phân khúc tự động '" + segment.getName()
                                + "': tên phân khúc này là khóa để hệ thống tự gán khách. "
                                + "Bạn vẫn sửa được mô tả và màu.");
            }
            if (reservedAutoNames().stream().anyMatch(n -> n.equalsIgnoreCase(name))) {
                throw new BadRequestException(
                        "'" + name + "' là tên phân khúc tự động, không dùng lại được.");
            }
            if (segmentRepository.existsByNameIgnoreCase(name)) {
                throw new BadRequestException("Phân khúc đã tồn tại: " + name);
            }
        }
        segment.setName(name);
        segment.setDescription(request.description());
        segment.setColor(request.color());
        return toSummary(segmentRepository.save(segment));
    }

    /**
     * Xoá phân khúc: FK cascade gỡ luôn thành viên và quy tắc voucher liên kết.
     *
     * <p>Chặn xoá phân khúc {@code auto} — chúng do migration seed, xoá là mất vĩnh viễn
     * (job đồng bộ không tạo lại) và gỡ sạch thành viên theo cascade.
     */
    @Transactional
    public void delete(UUID segmentId) {
        CustomerSegment segment = findSegment(segmentId);
        if (isAuto(segment)) {
            throw new BadRequestException(
                    "Không thể xoá phân khúc tự động '" + segment.getName()
                            + "' — đây là phân khúc do hệ thống quản lý.");
        }
        segmentRepository.delete(segment);
    }

    private static boolean isAuto(CustomerSegment segment) {
        return !"manual".equals(segment.getBuildMode());
    }

    private List<String> reservedAutoNames() {
        return segmentRepository.findByBuildModeOrderByNameAsc("auto")
                .stream().map(CustomerSegment::getName).toList();
    }

    /** Gán khách vào phân khúc; bỏ qua khách đã có để thao tác lặp không sinh lỗi. */
    @Transactional
    public SegmentSummary assignMembers(UUID segmentId, List<UUID> userIds) {
        findSegment(segmentId);
        if (userIds == null || userIds.isEmpty()) {
            return toSummary(findSegment(segmentId));
        }
        for (UUID userId : userIds) {
            CustomerSegmentMember.Key key = new CustomerSegmentMember.Key(segmentId, userId);
            if (!memberRepository.existsById(key)) {
                memberRepository.save(new CustomerSegmentMember(key));
            }
        }
        return toSummary(findSegment(segmentId));
    }

    @Transactional
    public SegmentSummary removeMembers(UUID segmentId, List<UUID> userIds) {
        findSegment(segmentId);
        if (userIds == null) {
            return toSummary(findSegment(segmentId));
        }
        for (UUID userId : userIds) {
            memberRepository.deleteById(new CustomerSegmentMember.Key(segmentId, userId));
        }
        return toSummary(findSegment(segmentId));
    }

    /** Danh sách id khách thuộc phân khúc — dùng cho bước xác nhận trước khi gán hàng loạt. */
    @Transactional(readOnly = true)
    public List<UUID> members(UUID segmentId) {
        findSegment(segmentId);
        return new ArrayList<>(memberRepository.findUserIdsBySegment(segmentId));
    }

    private CustomerSegment findSegment(UUID segmentId) {
        return segmentRepository.findById(segmentId)
                .orElseThrow(() -> new NotFoundException("Phân khúc khách hàng không tồn tại."));
    }

    private SegmentSummary toSummary(CustomerSegment segment) {
        return new SegmentSummary(
                segment.getId(), segment.getName(), segment.getDescription(), segment.getColor(),
                segment.getBuildMode(),
                memberRepository.countByIdSegmentId(segment.getId()));
    }

    /** Tạo / sửa phân khúc (admin). */
    public record SegmentRequest(
            @NotBlank(message = "Tên phân khúc không được để trống")
            @Size(max = 100, message = "Tên phân khúc tối đa 100 ký tự")
            String name,

            @Size(max = 500, message = "Mô tả tối đa 500 ký tự")
            String description,

            @Pattern(regexp = "^[a-z]+$", message = "Màu phân khúc chỉ gồm chữ thường (vd: emerald)")
            String color
    ) {
    }

    /** Phân khúc kèm số liệu, dùng cho bảng quản trị. */
    public record SegmentSummary(
            UUID id,
            String name,
            String description,
            String color,
            String buildMode,
            long memberCount
    ) {
    }
}
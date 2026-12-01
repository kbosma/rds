package nl.puurkroatie.rds.booking.service.impl;

import nl.puurkroatie.rds.paymentplan.service.PaymentPlanService;
import nl.puurkroatie.rds.auth.security.Authorities;
import nl.puurkroatie.rds.auth.security.TenantContext;
import nl.puurkroatie.rds.booking.dto.BookingLineDto;
import nl.puurkroatie.rds.booking.entity.Accommodation;
import nl.puurkroatie.rds.booking.entity.Booking;
import nl.puurkroatie.rds.booking.entity.BookingLine;
import nl.puurkroatie.rds.booking.entity.Supplier;
import nl.puurkroatie.rds.booking.mapper.BookingLineMapper;
import nl.puurkroatie.rds.booking.repository.AccommodationRepository;
import nl.puurkroatie.rds.booking.repository.BookingLineRepository;
import nl.puurkroatie.rds.booking.repository.BookingRepository;
import nl.puurkroatie.rds.booking.repository.SupplierRepository;
import nl.puurkroatie.rds.booking.service.BookingLineService;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Service
@Transactional
public class BookingLineServiceImpl implements BookingLineService {

    private final BookingLineRepository bookingLineRepository;
    private final BookingRepository bookingRepository;
    private final AccommodationRepository accommodationRepository;
    private final SupplierRepository supplierRepository;
    private final BookingLineMapper bookingLineMapper;
    private final PaymentPlanService paymentPlanService;

    public BookingLineServiceImpl(BookingLineRepository bookingLineRepository,
                                  BookingRepository bookingRepository,
                                  AccommodationRepository accommodationRepository,
                                  SupplierRepository supplierRepository,
                                  BookingLineMapper bookingLineMapper,
                                  PaymentPlanService paymentPlanService) {
        this.bookingLineRepository = bookingLineRepository;
        this.bookingRepository = bookingRepository;
        this.accommodationRepository = accommodationRepository;
        this.supplierRepository = supplierRepository;
        this.bookingLineMapper = bookingLineMapper;
        this.paymentPlanService = paymentPlanService;
    }

    @Override
    @Transactional(readOnly = true)
    public List<BookingLineDto> findAll() {
        if (isAdmin()) {
            return bookingLineRepository.findAll().stream()
                    .map(bookingLineMapper::toDto)
                    .toList();
        }
        return bookingLineRepository.findByTenantOrganization(TenantContext.getOrganizationId()).stream()
                .map(bookingLineMapper::toDto)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<BookingLineDto> findByBookingId(UUID bookingId) {
        return bookingLineRepository.findByBookingBookingId(bookingId).stream()
                .filter(bl -> isAdmin() || bl.getTenantOrganization().equals(TenantContext.getOrganizationId()))
                .map(bookingLineMapper::toDto)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<BookingLineDto> findById(UUID bookingLineId) {
        return bookingLineRepository.findById(bookingLineId)
                .filter(bl -> isAdmin() || bl.getTenantOrganization().equals(TenantContext.getOrganizationId()))
                .map(bookingLineMapper::toDto);
    }

    @Override
    public BookingLineDto create(BookingLineDto dto) {
        Booking booking = bookingRepository.findById(dto.getBookingId())
                .orElseThrow(() -> new RuntimeException("Booking not found with id: " + dto.getBookingId()));
        Accommodation accommodation = accommodationRepository.findById(dto.getAccommodationId())
                .orElseThrow(() -> new RuntimeException("Accommodation not found with id: " + dto.getAccommodationId()));
        // Een losse accommodatie hoeft geen leverancier te hebben.
        Supplier supplier = dto.getSupplierId() == null ? null : supplierRepository.findById(dto.getSupplierId())
                .orElseThrow(() -> new RuntimeException("Supplier not found with id: " + dto.getSupplierId()));

        verifyOrganization(booking.getTenantOrganization());
        verifyOrganization(accommodation.getTenantOrganization());
        if (supplier != null) {
            verifyOrganization(supplier.getTenantOrganization());
        }

        BookingLine entity = new BookingLine(
                booking, accommodation, supplier,
                dto.getFromDate(), dto.getUntilDate(), dto.getPrice()
        );
        BookingLine saved = bookingLineRepository.save(entity);
        // Het totaal is veranderd: een nog niet gestart restant rekent mee.
        paymentPlanService.recalculateBalance(booking.getBookingId());
        return bookingLineMapper.toDto(saved);
    }

    @Override
    public BookingLineDto update(UUID bookingLineId, BookingLineDto dto) {
        BookingLine existing = bookingLineRepository.findById(bookingLineId)
                .orElseThrow(() -> new RuntimeException("BookingLine not found"));

        verifyOrganization(existing.getTenantOrganization());

        Booking booking = existing.getBooking();
        Accommodation accommodation = existing.getAccommodation();
        Supplier supplier = existing.getSupplier();

        BookingLine updated = new BookingLine(
                bookingLineId, booking, accommodation, supplier,
                dto.getFromDate(), dto.getUntilDate(), dto.getPrice()
        );
        BookingLine saved = bookingLineRepository.save(updated);
        // Het totaal is veranderd: een nog niet gestart restant rekent mee.
        paymentPlanService.recalculateBalance(booking.getBookingId());
        return bookingLineMapper.toDto(saved);
    }

    @Override
    public void delete(UUID bookingLineId) {
        BookingLine existing = bookingLineRepository.findById(bookingLineId)
                .orElseThrow(() -> new RuntimeException("BookingLine not found"));

        verifyOrganization(existing.getTenantOrganization());

        bookingLineRepository.deleteById(bookingLineId);
        // Het totaal is veranderd: een nog niet gestart restant rekent mee.
        paymentPlanService.recalculateBalance(existing.getBooking().getBookingId());
    }

    private boolean isAdmin() {
        return TenantContext.hasAuthority(Authorities.PLATFORM_ADMIN);
    }

    private void verifyOrganization(UUID organizationId) {
        if (!isAdmin() && !organizationId.equals(TenantContext.getOrganizationId())) {
            throw new AccessDeniedException("Access denied: resource belongs to another organization");
        }
    }
}

package com.vehicle.servicecenter.config;

import com.vehicle.servicecenter.entity.*;
import com.vehicle.servicecenter.enums.*;
import com.vehicle.servicecenter.repository.*;
import com.vehicle.servicecenter.service.SettingService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

@Component
@ConditionalOnProperty(name = "app.demo-data.enabled", havingValue = "true", matchIfMissing = true)
public class DataInitializer implements CommandLineRunner {

    private static final Logger log = LoggerFactory.getLogger(DataInitializer.class);

    private final RoleRepository roleRepository;
    private final UserRepository userRepository;
    private final CustomerRepository customerRepository;
    private final MechanicRepository mechanicRepository;
    private final VehicleRepository vehicleRepository;
    private final ServiceCategoryRepository categoryRepository;
    private final SupplierRepository supplierRepository;
    private final SparePartRepository sparePartRepository;
    private final InventoryTransactionRepository inventoryTxRepository;
    private final AppointmentRepository appointmentRepository;
    private final ServiceJobRepository serviceJobRepository;
    private final ServiceStatusHistoryRepository historyRepository;
    private final ServicePartRepository servicePartRepository;
    private final InvoiceRepository invoiceRepository;
    private final PaymentRepository paymentRepository;
    private final ServiceReminderRepository reminderRepository;
    private final NotificationRepository notificationRepository;
    private final CustomerReviewRepository reviewRepository;
    private final ServiceContractorRepository contractorRepository;
    private final SettingService settingService;
    private final PasswordEncoder passwordEncoder;

    public DataInitializer(RoleRepository roleRepository,
                           UserRepository userRepository,
                           CustomerRepository customerRepository,
                           MechanicRepository mechanicRepository,
                           VehicleRepository vehicleRepository,
                           ServiceCategoryRepository categoryRepository,
                           SupplierRepository supplierRepository,
                           SparePartRepository sparePartRepository,
                           InventoryTransactionRepository inventoryTxRepository,
                           AppointmentRepository appointmentRepository,
                           ServiceJobRepository serviceJobRepository,
                           ServiceStatusHistoryRepository historyRepository,
                           ServicePartRepository servicePartRepository,
                           InvoiceRepository invoiceRepository,
                           PaymentRepository paymentRepository,
                           ServiceReminderRepository reminderRepository,
                           NotificationRepository notificationRepository,
                           CustomerReviewRepository reviewRepository,
                           ServiceContractorRepository contractorRepository,
                           SettingService settingService,
                           PasswordEncoder passwordEncoder) {
        this.roleRepository = roleRepository;
        this.userRepository = userRepository;
        this.customerRepository = customerRepository;
        this.mechanicRepository = mechanicRepository;
        this.vehicleRepository = vehicleRepository;
        this.categoryRepository = categoryRepository;
        this.supplierRepository = supplierRepository;
        this.sparePartRepository = sparePartRepository;
        this.inventoryTxRepository = inventoryTxRepository;
        this.appointmentRepository = appointmentRepository;
        this.serviceJobRepository = serviceJobRepository;
        this.historyRepository = historyRepository;
        this.servicePartRepository = servicePartRepository;
        this.invoiceRepository = invoiceRepository;
        this.paymentRepository = paymentRepository;
        this.reminderRepository = reminderRepository;
        this.notificationRepository = notificationRepository;
        this.reviewRepository = reviewRepository;
        this.contractorRepository = contractorRepository;
        this.settingService = settingService;
        this.passwordEncoder = passwordEncoder;
    }

    @Override
    @Transactional
    public void run(String... args) {
        // Ensure roles always exist
        Role adminRole = ensureRole(RoleName.ROLE_ADMIN, "Full system administrator access");
        Role mechanicRole = ensureRole(RoleName.ROLE_MECHANIC, "Assigned vehicle repair and inspection access");
        Role customerRole = ensureRole(RoleName.ROLE_CUSTOMER, "Customer self-service portal access");

        // Ensure default settings exist
        settingService.setValue("company.name", settingService.getValue("company.name", "AutoCare Pro Service Center"), "Service Center Name");
        settingService.setValue("company.address", settingService.getValue("company.address", "42 Industrial Estate, Ring Road, Bengaluru - 560001"), "Business Address");
        settingService.setValue("company.phone", settingService.getValue("company.phone", "+91 80 4567 8900"), "Contact Phone");
        settingService.setValue("company.email", settingService.getValue("company.email", "service@autocarepro.in"), "Support Email");
        settingService.setValue("company.gstin", settingService.getValue("company.gstin", "29AABCA1234F1Z5"), "Company GSTIN");
        settingService.setValue("billing.default_gst_rate", settingService.getValue("billing.default_gst_rate", "18.00"), "Default GST %");
        settingService.setValue("appointment.max_per_slot", settingService.getValue("appointment.max_per_slot", "4"), "Max Appointments Per Slot");
        settingService.setValue("appointment.time_slots", settingService.getValue("appointment.time_slots",
                "09:00 AM - 11:00 AM,11:00 AM - 01:00 PM,02:00 PM - 04:00 PM,04:00 PM - 06:00 PM"), "Available Time Slots");

        if (userRepository.count() > 0) {
            // Ensure sample reviews & partner contractors exist and have valid categories on existing DBs
            seedReviewsAndContractors();
            return; // Do not overwrite existing database records
        }

        log.info("Initializing development sample data for AutoCare Pro Service Center...");

        // 1. Users: 1 Admin, 2 Mechanics, 3 Customers
        User admin = createUser("Rajesh Kumar", "admin@autocare.com", "+91 98450 11100", "Admin@123", adminRole);

        User mechUser1 = createUser("Vikram Sharma", "vikram@autocare.com", "+91 98450 22201", "Mechanic@123", mechanicRole);
        Mechanic mech1 = createMechanic("MEC-2601-101", mechUser1, "Indiranagar, Bengaluru", "Engine & Transmission", 8, AvailabilityStatus.BUSY, new BigDecimal("48000"), LocalDate.now().minusYears(3));

        User mechUser2 = createUser("Suresh Nair", "suresh@autocare.com", "+91 98450 22202", "Mechanic@123", mechanicRole);
        Mechanic mech2 = createMechanic("MEC-2601-102", mechUser2, "Koramangala, Bengaluru", "Electrical, AC & Diagnostics", 6, AvailabilityStatus.AVAILABLE, new BigDecimal("42000"), LocalDate.now().minusYears(2));

        User custUser1 = createUser("Arjun Mehta", "arjun@example.com", "+91 98801 33301", "Customer@123", customerRole);
        Customer cust1 = createCustomer("CUS-2601-201", custUser1, "14 MG Road, Ashok Nagar", "Bengaluru", "Karnataka", "560001", LocalDate.now().minusMonths(8));

        User custUser2 = createUser("Priya Menon", "priya@example.com", "+91 98801 33302", "Customer@123", customerRole);
        Customer cust2 = createCustomer("CUS-2601-202", custUser2, "88 HSR Layout Sector 2", "Bengaluru", "Karnataka", "560102", LocalDate.now().minusMonths(5));

        User custUser3 = createUser("Karthik Reddy", "karthik@example.com", "+91 98801 33303", "Customer@123", customerRole);
        Customer cust3 = createCustomer("CUS-2601-203", custUser3, "21 Jubilee Hills Road 36", "Hyderabad", "Telangana", "500033", LocalDate.now().minusMonths(2));

        // 2. Service Categories
        ServiceCategory catPeriodic = categoryRepository.save(new ServiceCategory("Periodic Maintenance", "Complete oil change, filter replacement, fluid top-up, and 40-point check", new BigDecimal("2800.00"), new BigDecimal("3.0")));
        ServiceCategory catBrake = categoryRepository.save(new ServiceCategory("Brake & Suspension", "Brake pad replacement, rotor skimming, caliper & suspension inspection", new BigDecimal("2200.00"), new BigDecimal("2.5")));
        ServiceCategory catAc = categoryRepository.save(new ServiceCategory("AC & Cooling Service", "AC gas refill, compressor diagnostics, cabin filter & radiator check", new BigDecimal("1800.00"), new BigDecimal("2.0")));
        ServiceCategory catEngine = categoryRepository.save(new ServiceCategory("Engine Diagnostics", "OBD-II scanning, misfire diagnosis, timing belt & fuel injector service", new BigDecimal("3500.00"), new BigDecimal("4.0")));
        ServiceCategory catWheel = categoryRepository.save(new ServiceCategory("Wheel Alignment & Balancing", "Computerized 3D wheel alignment, balancing & tyre rotation", new BigDecimal("1200.00"), new BigDecimal("1.5")));
        ServiceCategory catDetailing = categoryRepository.save(new ServiceCategory("Full Body Wash & Detailing", "Interior vacuum, foam wash, underbody coat & ceramic polish", new BigDecimal("1500.00"), new BigDecimal("2.0")));

        // 3. Vehicles
        Vehicle v1 = createVehicle(cust1, "KA01AB1234", "Hyundai", "Creta SX", 2022, VehicleType.SUV, FuelType.PETROL, "Phantom Black", 24500, "MALC381CLNM123456");
        Vehicle v2 = createVehicle(cust1, "KA03MN7890", "Honda", "City VX", 2020, VehicleType.SEDAN, FuelType.PETROL, "Pearl White", 42300, "MAKGM652ALN789012");
        Vehicle v3 = createVehicle(cust2, "KA05CD4567", "Maruti Suzuki", "Baleno Alpha", 2023, VehicleType.HATCHBACK, FuelType.PETROL, "Nexa Blue", 15800, "MA3EWDE1S00456789");
        Vehicle v4 = createVehicle(cust2, "KA01EV9988", "Tata", "Nexon EV Max", 2024, VehicleType.SUV, FuelType.ELECTRIC, "Daytona Grey", 9200, "MAT627125PNEV9988");
        Vehicle v5 = createVehicle(cust3, "TS09EF3210", "Toyota", "Innova Crysta", 2021, VehicleType.MUV, FuelType.DIESEL, "Silver Metallic", 58400, "MBJB83EM000321045");

        // 4. Suppliers & Spare Parts
        Supplier sup1 = createSupplier("Bosch Auto Parts India", "Anil Verma", "+91 98200 44110", "sales@boschparts-demo.in", "Peenya Industrial Area, Bengaluru", "29AAACB1234C1Z2");
        Supplier sup2 = createSupplier("Castrol Lubricants Dist.", "Meera Pillai", "+91 98200 44220", "orders@castrol-demo.in", "Whitefield, Bengaluru", "29AAACC5678D1Z8");
        Supplier sup3 = createSupplier("Exide & Amaron Hub", "Deepak Joshi", "+91 98200 44330", "info@batteryhub-demo.in", "Jayanagar, Bengaluru", "29AAACE9012E1Z4");

        SparePart pOil = createPart("SP-OIL-001", "Synthetic Engine Oil 5W-30 (4L)", "Lubricants", "Castrol EDGE fully synthetic motor oil", "Castrol", sup2, new BigDecimal("2100"), new BigDecimal("2850"), 24, 8, admin);
        SparePart pOilFilter = createPart("SP-FLT-002", "OEM Oil Filter Cartridge", "Filters", "High-efficiency spin-on engine oil filter", "Bosch", sup1, new BigDecimal("280"), new BigDecimal("450"), 30, 10, admin);
        SparePart pAirFilter = createPart("SP-FLT-003", "Engine Air Filter Element", "Filters", "Multi-layer dust filtration element", "Bosch", sup1, new BigDecimal("350"), new BigDecimal("590"), 4, 8, admin); // Low stock!
        SparePart pBrakePad = createPart("SP-BRK-004", "Ceramic Front Brake Pad Set", "Brakes", "Low-noise ceramic front brake pads", "Bosch", sup1, new BigDecimal("1450"), new BigDecimal("2200"), 12, 5, admin);
        SparePart pCoolant = createPart("SP-CLN-005", "Long-Life Radiator Coolant (2L)", "Lubricants", "Pre-mixed anti-freeze engine coolant", "Castrol", sup2, new BigDecimal("320"), new BigDecimal("520"), 3, 6, admin); // Low stock!
        SparePart pCabinFilter = createPart("SP-AC-006", "Activated Carbon Cabin AC Filter", "AC & Cooling", "Odor & PM2.5 cabin filter", "Bosch", sup1, new BigDecimal("420"), new BigDecimal("690"), 14, 5, admin);
        SparePart pWiper = createPart("SP-WPR-007", "AeroTwin Wiper Blade Pair (24/16)", "Electrical", "All-weather frameless wiper blades", "Bosch", sup1, new BigDecimal("550"), new BigDecimal("890"), 18, 6, admin);
        SparePart pBattery = createPart("SP-BAT-008", "Automotive Battery 45Ah", "Electrical", "Maintenance-free AGM starter battery", "Amaron", sup3, new BigDecimal("3900"), new BigDecimal("5100"), 2, 4, admin); // Low stock!
        SparePart pSparkPlug = createPart("SP-IGN-009", "Iridium Spark Plug Set (4 pcs)", "Engine", "Long-life iridium ignition plugs", "Bosch", sup1, new BigDecimal("980"), new BigDecimal("1550"), 10, 4, admin);
        SparePart pAcGas = createPart("SP-AC-010", "R134a AC Refrigerant Can", "AC & Cooling", "Pure automotive air conditioning gas", "Bosch", sup1, new BigDecimal("450"), new BigDecimal("780"), 9, 5, admin);

        // 5. Appointments
        LocalDate today = LocalDate.now();
        Appointment apt1 = createAppointment("APT-2601-001", cust1, v1, catPeriodic, mech1, today.minusDays(15), "09:00 AM - 11:00 AM", "25,000 km periodic service and engine oil change.", AppointmentStatus.COMPLETED, "Completed on time.");
        Appointment apt2 = createAppointment("APT-2601-002", cust2, v3, catBrake, mech1, today.minusDays(6), "11:00 AM - 01:00 PM", "Squeaking sound while braking at highway speeds.", AppointmentStatus.COMPLETED, "Front brake pads replaced.");
        Appointment apt3 = createAppointment("APT-2601-003", cust3, v5, catEngine, mech1, today.minusDays(2), "09:00 AM - 11:00 AM", "Check engine warning light and slight vibration at idle.", AppointmentStatus.APPROVED, "Diagnostic bay assigned.");
        Appointment apt4 = createAppointment("APT-2601-004", cust1, v2, catAc, mech2, today, "02:00 PM - 04:00 PM", "AC cooling dropped noticeably in afternoon traffic.", AppointmentStatus.APPROVED, "AC technician scheduled.");
        Appointment apt5 = createAppointment("APT-2601-005", cust2, v4, catWheel, null, today.plusDays(1), "11:00 AM - 01:00 PM", "Steering pulls slightly to the left.", AppointmentStatus.PENDING, null);
        Appointment apt6 = createAppointment("APT-2601-006", cust3, v5, catDetailing, null, today.plusDays(3), "04:00 PM - 06:00 PM", "Interior deep clean and exterior ceramic polish.", AppointmentStatus.PENDING, null);

        // 6. Service Jobs with status history & parts
        ServiceJob job1 = createServiceJob("SRV-2601-101", apt1, v1, mech1, catPeriodic,
                "25,000 km periodic service and engine oil change.",
                "All belts healthy, brake pads at 70%, battery voltage 12.6V.",
                "Changed engine oil, oil filter, topped up coolant, washed & inspected.",
                new BigDecimal("5800"), new BigDecimal("2800"), ServiceStage.DELIVERED, 24500, today.minusDays(15), today.minusDays(14), today.minusDays(14), mechUser1);
        attachPart(job1, pOil, 1);
        attachPart(job1, pOilFilter, 1);
        job1.setActualCost(new BigDecimal("6100"));
        serviceJobRepository.save(job1);

        ServiceJob job2 = createServiceJob("SRV-2601-102", apt2, v3, mech1, catBrake,
                "Squeaking sound while braking at highway speeds.",
                "Front brake pads worn down to 2mm; rotors within spec.",
                "Replaced ceramic front brake pads, bled brake line, test drove.",
                new BigDecimal("4400"), new BigDecimal("2200"), ServiceStage.READY_FOR_DELIVERY, 15800, today.minusDays(6), today.minusDays(5), today.minusDays(5), mechUser1);
        attachPart(job2, pBrakePad, 1);
        job2.setActualCost(new BigDecimal("4400"));
        serviceJobRepository.save(job2);

        ServiceJob job3 = createServiceJob("SRV-2601-103", apt3, v5, mech1, catEngine,
                "Check engine warning light and slight vibration at idle.",
                "OBD code P0302 detected — cylinder 2 misfire caused by worn spark plugs.",
                "Replacing iridium spark plug set and cleaning throttle body.",
                new BigDecimal("5500"), new BigDecimal("3500"), ServiceStage.SPARE_PARTS_REPLACEMENT, 58400, today.minusDays(2), today.plusDays(1), null, mechUser1);
        attachPart(job3, pSparkPlug, 1);
        job3.setActualCost(new BigDecimal("5050"));
        serviceJobRepository.save(job3);

        ServiceJob job4 = createServiceJob("SRV-2601-104", apt4, v2, mech2, catAc,
                "AC cooling dropped noticeably in afternoon traffic.",
                "Low refrigerant pressure and clogged cabin filter observed.",
                "Evacuated AC circuit; ready for gas refill & filter replacement.",
                new BigDecimal("3400"), new BigDecimal("1800"), ServiceStage.REPAIR_IN_PROGRESS, 42300, today, today.plusDays(1), null, mechUser2);
        attachPart(job4, pCabinFilter, 1);
        attachPart(job4, pAcGas, 1);
        job4.setActualCost(new BigDecimal("3270"));
        serviceJobRepository.save(job4);

        // Older completed job for richer monthly revenue chart
        ServiceJob job5 = createServiceJob("SRV-2612-090", null, v2, mech2, catPeriodic,
                "Annual 40,000 km maintenance.",
                "Routine wear checked; coolant level low.",
                "Full synthetic oil, oil filter, wiper blades, coolant top-up.",
                new BigDecimal("6500"), new BigDecimal("2800"), ServiceStage.DELIVERED, 40100, today.minusDays(45), today.minusDays(44), today.minusDays(44), mechUser2);
        attachPart(job5, pOil, 1);
        attachPart(job5, pOilFilter, 1);
        attachPart(job5, pWiper, 1);
        job5.setActualCost(new BigDecimal("6990"));
        serviceJobRepository.save(job5);

        ServiceJob job6 = createServiceJob("SRV-2611-074", null, v5, mech1, catBrake,
                "Rear suspension noise and brake overhaul.",
                "Front pads worn; rear shock bushes dry.",
                "Replaced pads & greased suspension mounts.",
                new BigDecimal("5200"), new BigDecimal("2600"), ServiceStage.DELIVERED, 54000, today.minusDays(82), today.minusDays(80), today.minusDays(80), mechUser1);
        attachPart(job6, pBrakePad, 1);
        job6.setActualCost(new BigDecimal("4800"));
        serviceJobRepository.save(job6);

        // 7. Invoices & Payments (with Indian GST 18%)
        createSeedInvoice("INV-2601-101", job1, new BigDecimal("2800"), new BigDecimal("3300"), new BigDecimal("300"), new BigDecimal("200"), new BigDecimal("18.00"), today.minusDays(14), PaymentStatus.PAID, new BigDecimal("7316.00"), PaymentMethod.UPI, admin, today.minusDays(14).atTime(16, 30));
        createSeedInvoice("INV-2601-102", job2, new BigDecimal("2200"), new BigDecimal("2200"), BigDecimal.ZERO, BigDecimal.ZERO, new BigDecimal("18.00"), today.minusDays(5), PaymentStatus.PARTIALLY_PAID, new BigDecimal("3000.00"), PaymentMethod.CARD, admin, today.minusDays(5).atTime(15, 10));
        createSeedInvoice("INV-2612-090", job5, new BigDecimal("2800"), new BigDecimal("4190"), BigDecimal.ZERO, new BigDecimal("250"), new BigDecimal("18.00"), today.minusDays(44), PaymentStatus.PAID, new BigDecimal("7953.20"), PaymentMethod.NET_BANKING, admin, today.minusDays(44).atTime(18, 0));
        createSeedInvoice("INV-2611-074", job6, new BigDecimal("2600"), new BigDecimal("2200"), new BigDecimal("400"), BigDecimal.ZERO, new BigDecimal("18.00"), today.minusDays(80), PaymentStatus.PAID, new BigDecimal("6136.00"), PaymentMethod.UPI, admin, today.minusDays(80).atTime(17, 15));

        // 8. Service Reminders
        createReminder(cust1, v1, today.minusDays(14), today.plusMonths(6).minusDays(14), 34500, "Next Scheduled Maintenance for KA01AB1234", ReminderStatus.UPCOMING);
        createReminder(cust2, v3, today.minusDays(5), today.plusMonths(6).minusDays(5), 25800, "Brake & Periodic Checkup for KA05CD4567", ReminderStatus.UPCOMING);
        createReminder(cust3, v5, today.minusDays(190), today.plusDays(4), 60000, "60,000 km Major Service Due for TS09EF3210", ReminderStatus.DUE);

        // 9. Notifications
        saveNotif(admin, NotificationType.LOW_STOCK_ALERT, "Low Stock Alert: 3 Spare Parts", "Engine Air Filter, Radiator Coolant, and 45Ah Battery are below minimum threshold levels.", "/inventory?lowStock=true");
        saveNotif(custUser1, NotificationType.SERVICE_UPDATE, "AC Service In Progress", "Your Honda City VX (KA03MN7890) is currently in Repair In Progress stage. Track live using SRV-2601-104.", "/tracking?code=SRV-2601-104");
        saveNotif(custUser3, NotificationType.SERVICE_REMINDER, "Service Reminder: TS09EF3210", "Your Toyota Innova Crysta is approaching its 60,000 km maintenance milestone.", "/appointments/new");
        saveNotif(mechUser1, NotificationType.SERVICE_UPDATE, "Assigned Job SRV-2601-103", "Toyota Innova Crysta is awaiting spark plug replacement & throttle cleaning.", "/services/" + job3.getId());

        seedReviewsAndContractors();
        log.info("Sample data initialized successfully! Demo login accounts ready.");
    }

    private void seedReviewsAndContractors() {
        // Replace old brochure-like sample reviews once if detected (never touches user-submitted reviews)
        boolean hasLegacySeed = reviewRepository.findAll().stream()
                .anyMatch(r -> "Best transparent service experience!".equals(r.getTitle()));
        if (hasLegacySeed) {
            reviewRepository.findAll().stream()
                    .filter(r -> List.of(
                            "Best transparent service experience!",
                            "Quick brake pad replacement",
                            "Diagnosed misfire in 30 minutes",
                            "Chilling AC cooling restored",
                            "Spot-on 3D wheel alignment",
                            "Showroom-like ceramic finish"
                    ).contains(r.getTitle()))
                    .forEach(reviewRepository::delete);
        }

        List<ServiceCategory> cats = categoryRepository.findAll();
        ServiceCategory periodic = cats.stream().filter(c -> c.getName().contains("Periodic")).findFirst().orElse(cats.isEmpty() ? null : cats.get(0));
        ServiceCategory brake = cats.stream().filter(c -> c.getName().contains("Brake")).findFirst().orElse(periodic);
        ServiceCategory ac = cats.stream().filter(c -> c.getName().contains("AC")).findFirst().orElse(periodic);
        ServiceCategory engine = cats.stream().filter(c -> c.getName().contains("Engine")).findFirst().orElse(periodic);
        ServiceCategory wheel = cats.stream().filter(c -> c.getName().contains("Wheel")).findFirst().orElse(periodic);
        ServiceCategory detailing = cats.stream().filter(c -> c.getName().contains("Detail") || c.getName().contains("Wash")).findFirst().orElse(periodic);

        User arjun = userRepository.findByEmailIgnoreCase("arjun@example.com").orElse(null);
        User priya = userRepository.findByEmailIgnoreCase("priya@example.com").orElse(null);
        User karthik = userRepository.findByEmailIgnoreCase("karthik@example.com").orElse(null);

        if (reviewRepository.count() == 0) {
            LocalDateTime now = LocalDateTime.now();
            saveReview(arjun, "Arjun Mehta", "2022 Hyundai Creta SX · 24,500 km", periodic, 5, true,
                    "Clear estimate and smooth live tracking",
                    "Dropped the car at 9:15 AM for the 25k service. Oil and filter change took until late afternoon as promised. Liked seeing each stage update instead of having to call the advisor three times. Final GST bill was within ₹150 of the quote.",
                    now.minusDays(12));
            saveReview(priya, "Priya Menon", "2023 Maruti Baleno Alpha · 15,800 km", brake, 4, true,
                    "Brake squeak is gone, slight wait at billing",
                    "Mechanic Vikram actually showed me the worn front brake pads before replacing them with Bosch ones, which I appreciated. Braking feels solid now. Only minor gripe was waiting around 25 minutes at the desk while the invoice was finalized on a busy Saturday.",
                    now.minusDays(23));
            saveReview(karthik, "Karthik Reddy", "2021 Toyota Innova Crysta · 58,400 km", engine, 5, true,
                    "Found the misfire issue quickly",
                    "Check engine light came on during my highway drive. They hooked up the OBD scanner right after intake and traced it to a worn spark plug on cylinder 2. Idling is noticeably smoother after plug replacement and throttle body cleaning.",
                    now.minusDays(34));
            saveReview(arjun, "Arjun Mehta", "2020 Honda City VX · 42,300 km", ac, 4, true,
                    "AC cools much better in traffic now",
                    "Cooling had dropped badly in afternoon traffic. Cabin filter was completely choked and refrigerant pressure was low. Refill and filter swap fixed it properly. Would be nice if they gave a heads-up earlier when the afternoon bay got backed up.",
                    now.minusDays(49));
            saveReview(null, "Sandeep Kulkarni", "2019 Tata Nexon Diesel · 61,200 km", periodic, 3, false,
                    "Good mechanical work, delivery was delayed",
                    "Work itself seems clean and no unnecessary add-ons were pushed, which is rare. However, promised delivery was 5 PM and I actually got the keys around 6:45 PM because of washing bay rush. Hope they manage weekend slot buffers better.",
                    now.minusDays(61));
            saveReview(null, "Divya Nair", "2022 Kia Seltos HTX · 28,900 km", wheel, 4, true,
                    "Steering pull fixed after 3D alignment",
                    "Had mild left pull after hitting a pothole on Outer Ring Road. Alignment printout before and after was shared clearly. Tyres feel balanced up to 100 kmph. Parking outside is a bit tight during peak morning drop-off.",
                    now.minusDays(78));
            saveReview(null, "Rohan Verma", "2023 VW Virtus GT · 11,400 km", detailing, 5, true,
                    "Thorough interior cleaning without harsh smell",
                    "Booked foam wash and interior deep clean before a family trip. They got coffee stains out of the rear fabric mat and avoided spraying overly glossy silicone on the dashboard. Took about 2.5 hours total.",
                    now.minusDays(96));
            saveReview(null, "Manish Tiwari", "2021 Honda Amaze · 36,000 km", ac, 4, false,
                    "Fair pricing compared to authorized showroom",
                    "Quoted almost 40% less than the dealer for AC coil cleaning and gas top-up. Car smells fresh now and cooling is steady. Digital invoice had proper GST breakup which helped me claim reimbursement.",
                    now.minusDays(114));
        } else if (!cats.isEmpty()) {
            // Backfill service categories on previously seeded reviews that were inserted with null category
            for (CustomerReview r : reviewRepository.findAll()) {
                if (r.getServiceCategory() == null && r.getTitle() != null) {
                    ServiceCategory matched = switch (r.getTitle()) {
                        case "Clear estimate and smooth live tracking", "Good mechanical work, delivery was delayed" -> periodic;
                        case "Brake squeak is gone, slight wait at billing" -> brake;
                        case "Found the misfire issue quickly" -> engine;
                        case "AC cools much better in traffic now", "Fair pricing compared to authorized showroom" -> ac;
                        case "Steering pull fixed after 3D alignment" -> wheel;
                        case "Thorough interior cleaning without harsh smell" -> detailing;
                        default -> null;
                    };
                    if (matched != null) {
                        r.setServiceCategory(matched);
                        if (r.getUser() == null) {
                            if ("Arjun Mehta".equals(r.getReviewerName())) r.setUser(arjun);
                            else if ("Priya Menon".equals(r.getReviewerName())) r.setUser(priya);
                            else if ("Karthik Reddy".equals(r.getReviewerName())) r.setUser(karthik);
                        }
                        reviewRepository.save(r);
                    }
                }
            }
        }
        if (contractorRepository.count() == 0) {
            saveContractor("Apex Paint & Bodyworks", "Manoj Deshmukh", "Denting & Painting", "+91 98451 60101", "apexbody@autocare-partner.in", "Bengaluru", 12, new BigDecimal("4.9"), 340, "From ₹2,499 / panel", "Dust-free paint booth, OEM color-match computerized mixing, and insurance claim body repair.", AvailabilityStatus.AVAILABLE);
            saveContractor("VoltDrive EV & Hybrid Lab", "Nikhil Rao", "EV & Hybrid Diagnostics", "+91 98451 60202", "voltdrive@autocare-partner.in", "Bengaluru", 7, new BigDecimal("4.8"), 195, "₹1,499 inspection", "High-voltage battery health testing, BMS diagnostics, charger repair, and thermal coolant service.", AvailabilityStatus.AVAILABLE);
            saveContractor("Precision Tyre & Alignment Hub", "Ramesh Shetty", "Tyres & Wheel Care", "+91 98451 60303", "precision@autocare-partner.in", "Hyderabad", 10, new BigDecimal("4.7"), 520, "From ₹899 / axle", "Authorized 3D computerized laser alignment, nitrogen filling, alloy straightening, and tyre fitment.", AvailabilityStatus.AVAILABLE);
            saveContractor("ShieldPro Ceramic & Glass", "Kavita Nair", "Detailing & Windshields", "+91 98451 60404", "shieldpro@autocare-partner.in", "Bengaluru", 9, new BigDecimal("4.9"), 280, "From ₹1,799 package", "9H ceramic coating, PPF paint protection film, acoustic windshield replacement, and headlamp restoration.", AvailabilityStatus.BUSY);
            saveContractor("TorqueMax Transmission Works", "Harish Gowda", "Engine & Gearbox", "+91 98451 60505", "torquemax@autocare-partner.in", "Chennai", 15, new BigDecimal("4.8"), 410, "Custom quote", "Automatic DSG/CVT/AMT gearbox rebuilds, turbocharger overhauls, and precision engine reboring.", AvailabilityStatus.AVAILABLE);
            saveContractor("FrostLine Auto Climate", "Imran Khan", "AC & Cooling Service", "+91 98451 60606", "frostline@autocare-partner.in", "Hyderabad", 8, new BigDecimal("4.6"), 265, "From ₹1,299 refill", "Compressor overhaul, evaporator coil replacement, leak detection, and dual-zone climate calibration.", AvailabilityStatus.AVAILABLE);
        }
    }

    private void saveReview(User user, String name, String vehicle, ServiceCategory cat, int rating, boolean verified, String title, String comment, LocalDateTime createdAt) {
        CustomerReview r = new CustomerReview();
        r.setUser(user);
        r.setReviewerName(name);
        r.setVehicleModel(vehicle);
        r.setServiceCategory(cat);
        r.setRating(rating);
        r.setTitle(title);
        r.setComment(comment);
        r.setVerified(verified);
        r.setCreatedAt(createdAt);
        reviewRepository.save(r);
    }

    private void saveContractor(String company, String person, String specialty, String phone, String email,
                                String city, int exp, BigDecimal rating, int jobs, String rateNote, String desc, AvailabilityStatus status) {
        ServiceContractor sc = new ServiceContractor();
        sc.setCompanyName(company);
        sc.setContactPerson(person);
        sc.setSpecialty(specialty);
        sc.setPhone(phone);
        sc.setEmail(email);
        sc.setCity(city);
        sc.setExperienceYears(exp);
        sc.setRating(rating);
        sc.setCompletedJobs(jobs);
        sc.setRateNote(rateNote);
        sc.setDescription(desc);
        sc.setAvailabilityStatus(status);
        sc.setVerified(true);
        contractorRepository.save(sc);
    }

    private Role ensureRole(RoleName name, String desc) {
        return roleRepository.findByName(name).orElseGet(() -> roleRepository.save(new Role(name, desc)));
    }

    private User createUser(String fullName, String email, String phone, String rawPwd, Role role) {
        User u = new User();
        u.setFullName(fullName);
        u.setEmail(email);
        u.setPhone(phone);
        u.setPassword(passwordEncoder.encode(rawPwd));
        u.setRole(role);
        u.setStatus(AccountStatus.ACTIVE);
        return userRepository.save(u);
    }

    private Customer createCustomer(String code, User user, String addr, String city, String state, String pin, LocalDate regDate) {
        Customer c = new Customer();
        c.setCustomerCode(code);
        c.setUser(user);
        c.setAddress(addr);
        c.setCity(city);
        c.setState(state);
        c.setPincode(pin);
        c.setRegistrationDate(regDate);
        return customerRepository.save(c);
    }

    private Mechanic createMechanic(String code, User user, String addr, String spec, int exp, AvailabilityStatus avail, BigDecimal salary, LocalDate joined) {
        Mechanic m = new Mechanic();
        m.setMechanicCode(code);
        m.setUser(user);
        m.setAddress(addr);
        m.setSpecialization(spec);
        m.setExperienceYears(exp);
        m.setAvailabilityStatus(avail);
        m.setSalary(salary);
        m.setJoiningDate(joined);
        return mechanicRepository.save(m);
    }

    private Vehicle createVehicle(Customer owner, String reg, String brand, String model, int year, VehicleType type, FuelType fuel, String color, int mileage, String chassis) {
        Vehicle v = new Vehicle();
        v.setCustomer(owner);
        v.setRegistrationNumber(reg);
        v.setBrand(brand);
        v.setModel(model);
        v.setManufacturingYear(year);
        v.setVehicleType(type);
        v.setFuelType(fuel);
        v.setColor(color);
        v.setCurrentMileage(mileage);
        v.setChassisNumber(chassis);
        return vehicleRepository.save(v);
    }

    private Supplier createSupplier(String name, String contact, String phone, String email, String addr, String gstin) {
        Supplier s = new Supplier();
        s.setName(name);
        s.setContactPerson(contact);
        s.setPhone(phone);
        s.setEmail(email);
        s.setAddress(addr);
        s.setGstin(gstin);
        return supplierRepository.save(s);
    }

    private SparePart createPart(String code, String name, String cat, String desc, String mfg, Supplier sup, BigDecimal buy, BigDecimal sell, int qty, int min, User actor) {
        SparePart p = new SparePart();
        p.setPartCode(code);
        p.setName(name);
        p.setCategory(cat);
        p.setDescription(desc);
        p.setManufacturer(mfg);
        p.setSupplier(sup);
        p.setPurchasePrice(buy);
        p.setSellingPrice(sell);
        p.setAvailableQuantity(qty);
        p.setMinStockLevel(min);
        p = sparePartRepository.save(p);

        InventoryTransaction tx = new InventoryTransaction();
        tx.setSparePart(p);
        tx.setTransactionType(TransactionType.PURCHASE);
        tx.setQuantityChange(qty);
        tx.setStockAfter(qty);
        tx.setUnitPrice(buy);
        tx.setReferenceCode("INIT-PO");
        tx.setRemarks("Opening inventory balance");
        tx.setPerformedBy(actor);
        tx.setTransactionDate(LocalDateTime.now().minusDays(20));
        inventoryTxRepository.save(tx);
        return p;
    }

    private Appointment createAppointment(String code, Customer c, Vehicle v, ServiceCategory cat, Mechanic mech, LocalDate date, String slot, String problem, AppointmentStatus status, String remarks) {
        Appointment a = new Appointment();
        a.setAppointmentCode(code);
        a.setCustomer(c);
        a.setVehicle(v);
        a.setServiceCategory(cat);
        a.setAssignedMechanic(mech);
        a.setAppointmentDate(date);
        a.setTimeSlot(slot);
        a.setProblemDescription(problem);
        a.setStatus(status);
        a.setAdminRemarks(remarks);
        return appointmentRepository.save(a);
    }

    private ServiceJob createServiceJob(String code, Appointment apt, Vehicle v, Mechanic mech, ServiceCategory cat,
                                        String problem, String inspection, String repair,
                                        BigDecimal est, BigDecimal labor, ServiceStage stage, int odo,
                                        LocalDate start, LocalDate expected, LocalDate actual, User actor) {
        ServiceJob j = new ServiceJob();
        j.setServiceCode(code);
        j.setAppointment(apt);
        j.setCustomer(v.getCustomer());
        j.setVehicle(v);
        j.setAssignedMechanic(mech);
        j.setServiceCategory(cat);
        j.setProblemDescription(problem);
        j.setInspectionDetails(inspection);
        j.setRepairDetails(repair);
        j.setEstimatedCost(est);
        j.setLaborCost(labor);
        j.setActualCost(labor);
        j.setCurrentStage(stage);
        j.setOdometerReading(odo);
        j.setServiceStartDate(start);
        j.setExpectedCompletionDate(expected);
        j.setActualCompletionDate(actual);
        j = serviceJobRepository.save(j);

        // Seed history progression up to current stage
        List<ServiceStage> all = List.of(ServiceStage.values());
        for (int i = 0; i < all.size() && all.get(i).getOrder() <= stage.getOrder(); i++) {
            ServiceStage s = all.get(i);
            ServiceStatusHistory h = new ServiceStatusHistory(j, s, "Completed stage: " + s.getDisplayName(), actor);
            h.setChangedAt(start.atTime(9 + Math.min(i, 8), 15));
            historyRepository.save(h);
        }
        return j;
    }

    private void attachPart(ServiceJob job, SparePart part, int qty) {
        ServicePart sp = new ServicePart();
        sp.setServiceJob(job);
        sp.setSparePart(part);
        sp.setQuantity(qty);
        sp.setUnitPrice(part.getSellingPrice());
        sp.setTotalPrice(part.getSellingPrice().multiply(BigDecimal.valueOf(qty)));
        sp.setStockDeducted(true);
        servicePartRepository.save(sp);
    }

    private void createSeedInvoice(String invNo, ServiceJob job, BigDecimal labor, BigDecimal parts, BigDecimal additional, BigDecimal discount,
                                   BigDecimal gstRate, LocalDate invDate, PaymentStatus status, BigDecimal paid, PaymentMethod method, User actor, LocalDateTime payTime) {
        Invoice inv = new Invoice();
        inv.setInvoiceNumber(invNo);
        inv.setServiceJob(job);
        inv.setCustomer(job.getCustomer());
        inv.setVehicle(job.getVehicle());
        inv.setInvoiceDate(invDate);
        inv.setDueDate(invDate.plusDays(7));
        inv.setLaborCharges(labor);
        inv.setSparePartsCharges(parts);
        inv.setAdditionalCharges(additional);
        inv.setDiscount(discount);
        inv.setGstRate(gstRate);
        inv.setPaidAmount(paid);
        inv.setPaymentStatus(status);
        inv.recalculateTotals();
        inv.getItems().add(new InvoiceItem(inv, "LABOR", "Service & Labor: " + job.getServiceCategory().getName(), "998729", 1, labor));
        for (ServicePart sp : servicePartRepository.findByServiceJob_IdOrderByAddedAtAsc(job.getId())) {
            inv.getItems().add(new InvoiceItem(inv, "PART", sp.getSparePart().getName(), "8708", sp.getQuantity(), sp.getUnitPrice()));
        }
        if (additional.compareTo(BigDecimal.ZERO) > 0) {
            inv.getItems().add(new InvoiceItem(inv, "ADDITIONAL", "Shop Consumables & Environmental Fee", "998729", 1, additional));
        }
        inv = invoiceRepository.save(inv);

        if (paid.compareTo(BigDecimal.ZERO) > 0) {
            Payment p = new Payment();
            p.setPaymentReference("PAY-" + invNo.substring(4));
            p.setInvoice(inv);
            p.setAmount(paid);
            p.setPaymentMethod(method);
            p.setTransactionId("TXN" + Math.abs(invNo.hashCode()));
            p.setNotes("Recorded payment");
            p.setRecordedBy(actor);
            p.setPaymentDate(payTime);
            paymentRepository.save(p);
        }
    }

    private void createReminder(Customer c, Vehicle v, LocalDate last, LocalDate next, int mileage, String title, ReminderStatus status) {
        ServiceReminder r = new ServiceReminder();
        r.setCustomer(c);
        r.setVehicle(v);
        r.setLastServiceDate(last);
        r.setNextServiceDate(next);
        r.setRecommendedMileage(mileage);
        r.setIntervalMonths(6);
        r.setIntervalKm(10000);
        r.setTitle(title);
        r.setMessage("Recommended maintenance due by " + next + " or " + String.format("%,d", mileage) + " km.");
        r.setStatus(status);
        reminderRepository.save(r);
    }

    private void saveNotif(User user, NotificationType type, String title, String msg, String url) {
        Notification n = new Notification();
        n.setUser(user);
        n.setType(type);
        n.setTitle(title);
        n.setMessage(msg);
        n.setReferenceUrl(url);
        n.setRead(false);
        n.setEmailSent(false);
        notificationRepository.save(n);
    }
}

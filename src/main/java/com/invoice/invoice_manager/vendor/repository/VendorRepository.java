package com.invoice.invoice_manager.vendor.repository;

import com.invoice.invoice_manager.vendor.entity.Vendor;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;
import java.util.UUID;

@Repository
public interface VendorRepository extends JpaRepository<Vendor, UUID> {

    Optional<Vendor> findVendorByRegisteredNameEqualsIgnoreCase(String registeredName);

    Optional<Vendor> findVendorByGstinEqualsIgnoreCase(String gstin);

}

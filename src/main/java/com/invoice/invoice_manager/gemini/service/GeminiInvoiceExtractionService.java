package com.invoice.invoice_manager.gemini.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.google.genai.Client;
import com.google.genai.types.*;


import com.invoice.invoice_manager.invoice.dto.extraction.InvoiceExtractionResponseDto;
import lombok.extern.slf4j.Slf4j;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Slf4j
@Service
public class GeminiInvoiceExtractionService {

    private final Client geminiClient;
    private final String model;
    private final ObjectMapper objectMapper;

    public GeminiInvoiceExtractionService(
            Client geminiClient,
            ObjectMapper objectMapper,
            @Value("${gemini.model}") String model) {

        this.geminiClient = geminiClient;
        this.objectMapper = objectMapper;
        this.model = model;
    }

    private static final Set<String> SUPPORTED_MIME_TYPES =
            Set.of(
                    "application/pdf",
                    "image/jpeg",
                    "image/png"
            );


    public InvoiceExtractionResponseDto extractInvoices(
            Path filePath,
            String mimeType) {

        if (filePath == null || !Files.exists(filePath)) {
            throw new IllegalArgumentException(
                    "Invoice file does not exist"
            );
        }

        if (mimeType == null ||
                !SUPPORTED_MIME_TYPES.contains(mimeType)) {

            throw new IllegalArgumentException(
                    "Unsupported invoice file type: " + mimeType
            );
        }

        com.google.genai.types.File uploadedFile = null;

        try {

            // Step 1: Upload document to Gemini
            uploadedFile = geminiClient.files.upload(
                    filePath.toFile(),
                    UploadFileConfig.builder()
                            .mimeType(mimeType)
                            .build()
            );

            log.info("Invoice uploaded successfully to Gemini");

            // Step 2: Create prompt
            String prompt = buildInvoiceExtractionPrompt();

            // Step 3: Build structured output configuration
            GenerateContentConfig config =
                    GenerateContentConfig.builder()
                            .responseMimeType("application/json")
                            .responseSchema(buildInvoiceResponseSchema())
                            .candidateCount(1)
                            .build();

            // Step 4: Attach prompt and document
            Content content = Content.fromParts(
                    Part.fromText(prompt),
                    Part.fromUri(
                            uploadedFile.uri().get(),
                            mimeType
                    )
            );

            log.info("Sending invoice extraction request to Gemini...");

            // Step 5: Call Gemini
            GenerateContentResponse response =
                    geminiClient.models.generateContent(
                            model,
                            content,
                            config
                    );

            log.info("Gemini invoice extraction completed");

            // Step 6: Read JSON response
            String jsonResponse = response.text();

            if (jsonResponse == null || jsonResponse.isBlank()) {
                throw new IllegalStateException(
                        "Gemini returned an empty extraction response"
                );
            }

            // Step 7: Convert JSON into DTO
            InvoiceExtractionResponseDto extractionResponse =
                    objectMapper.readValue(
                            jsonResponse,
                            InvoiceExtractionResponseDto.class
                    );

            if (extractionResponse == null ||
                    extractionResponse.getInvoices() == null) {

                throw new IllegalStateException(
                        "Gemini response does not contain an invoices array"
                );
            }

            return extractionResponse;

        } catch (IOException exception) {

            throw new IllegalStateException(
                    "Failed to parse Gemini invoice extraction response",
                    exception
            );

        } catch (RuntimeException exception) {

            throw new IllegalStateException(
                    "Gemini invoice extraction failed",
                    exception
            );

        } finally {

            // Delete temporary file uploaded to Gemini
            if (uploadedFile != null) {

                try {

                    geminiClient.files.delete(
                            uploadedFile.name().get(),
                            null
                    );

                    log.info("Temporary Gemini file deleted successfully");

                } catch (Exception cleanupException) {

                    log.warn(
                            "Failed to delete temporary Gemini file: {}",
                            uploadedFile.name().orElse("unknown"),
                            cleanupException
                    );
                }
            }
        }
    }




    private Schema buildInvoiceResponseSchema() {

        // Line item schema
        Schema lineItemSchema = Schema.builder()
                .type(Type.Known.OBJECT)
                .properties(Map.of(
                        "description",
                        Schema.builder()
                                .type(Type.Known.STRING)
                                .nullable(true)
                                .build(),

                        "quantity",
                        Schema.builder()
                                .type(Type.Known.NUMBER)
                                .nullable(true)
                                .build(),

                        "unitPrice",
                        Schema.builder()
                                .type(Type.Known.NUMBER)
                                .nullable(true)
                                .build(),

                        "total",
                        Schema.builder()
                                .type(Type.Known.NUMBER)
                                .nullable(true)
                                .build()
                ))
                .required(List.of(
                        "description",
                        "quantity",
                        "unitPrice",
                        "total"
                ))
                .build();

        // Invoice schema
        Schema invoiceSchema = Schema.builder()
                .type(Type.Known.OBJECT)
                .properties(Map.ofEntries(

                        Map.entry("vendorName",
                                Schema.builder().type(Type.Known.STRING).nullable(true).build()),

                        Map.entry("gstin",
                                Schema.builder().type(Type.Known.STRING).nullable(true).build()),

                        Map.entry("invoiceNumber",
                                Schema.builder().type(Type.Known.STRING).nullable(true).build()),

                        Map.entry("invoiceDate",
                                Schema.builder().type(Type.Known.STRING).nullable(true).build()),

                        Map.entry("dueDate",
                                Schema.builder().type(Type.Known.STRING).nullable(true).build()),

                        Map.entry("currency",
                                Schema.builder().type(Type.Known.STRING).nullable(true).build()),

                        Map.entry("subtotal",
                                Schema.builder().type(Type.Known.NUMBER).nullable(true).build()),

                        Map.entry("taxAmount",
                                Schema.builder().type(Type.Known.NUMBER).nullable(true).build()),

                        Map.entry("totalAmount",
                                Schema.builder().type(Type.Known.NUMBER).nullable(true).build()),

                        Map.entry("sourcePageStart",
                                Schema.builder().type(Type.Known.INTEGER).nullable(true).build()),

                        Map.entry("sourcePageEnd",
                                Schema.builder().type(Type.Known.INTEGER).nullable(true).build()),

                        Map.entry("lineItems",
                                Schema.builder()
                                        .type(Type.Known.ARRAY)
                                        .items(lineItemSchema)
                                        .build())
                ))
                .required(List.of(
                        "vendorName",
                        "gstin",
                        "invoiceNumber",
                        "invoiceDate",
                        "dueDate",
                        "currency",
                        "subtotal",
                        "taxAmount",
                        "totalAmount",
                        "sourcePageStart",
                        "sourcePageEnd",
                        "lineItems"
                ))
                .build();

        // Root response schema
        return Schema.builder()
                .type(Type.Known.OBJECT)
                .properties(Map.of(
                        "invoices",
                        Schema.builder()
                                .type(Type.Known.ARRAY)
                                .items(invoiceSchema)
                                .build()
                ))
                .required(List.of("invoices"))
                .build();
    }


    private String buildInvoiceExtractionPrompt() {

        return """
            You are an invoice data extraction system.

            Analyse the complete uploaded document and identify all invoices
            present in it.

            IMPORTANT INSTRUCTIONS:

            1. Extract every invoice separately.
            2. A single PDF may contain multiple invoices.
            3. Do not combine information from different invoices.
            4. Extract only information explicitly present in the document.
            5. Never invent, estimate, or assume missing values.
            6. Return null for missing or unreadable fields.
            7. Preserve the invoice number exactly as printed.
            8. Extract the actual currency shown on the invoice.
            9. Do not assume the currency is INR.
            10. Extract line items separately.
            11. Do not calculate missing totals or taxes.
            12. Use ISO date format: yyyy-MM-dd.
            13. Page numbers must start from 1.
            14. Identify the first and last page belonging to each invoice.
            15. If no invoice is present, return an empty invoices array.
            16. Do not treat purchase orders, quotations, delivery notes,
                or payment receipts as invoices.
            17. Vendor name must represent the supplier or issuer of the invoice,
                not the customer, buyer, or bill-to party.    
            18. Extract the vendor name exactly as printed on the invoice.
                Do not replace it with a registered company name or infer it
                from other information.    
            19. Do not consider GSTIN mandatory for identifying an invoice.
                Extract it only when explicitly available.
            20. If the document is an image rather than a PDF, extract the
                invoice information normally. Page numbers are not applicable
                to individual images, so return null for source page fields.
            21. Extract the supplier or issuer name, not the customer,
                   buyer, bill-to party or recipient name.   
            22. Extract the supplier name exactly as printed on the invoice.
                   Do not replace it with an assumed registered company name.
                
            23. GSTIN is optional. Extract it only when it is visibly
                   present on the invoice. Otherwise return null.
                
            24. When processing a PDF, identify the page range occupied
                   by each invoice. Page numbering starts at 1.
                
            25. When processing a JPEG or PNG image, return null for
                   sourcePageStart and sourcePageEnd.
                
            26. If the uploaded document contains no invoice, return
                   an empty invoices array. Do not treat this as an
                   extraction error.
                
            27. Do not combine separate invoices into a single invoice.
                   Each invoice must be represented as an independent object.

            For each invoice, extract:

            - Vendor name
            - GSTIN
            - Invoice number
            - Invoice date
            - Due date
            - Currency
            - Subtotal
            - Tax amount
            - Total amount
            - Source page start
            - Source page end
            - Line items

            For each line item, extract:

            - Description
            - Quantity
            - Unit price
            - Total

            Do not include explanations or additional text.
            Return only the structured JSON response matching the
            provided response schema.
            """;
    }

}
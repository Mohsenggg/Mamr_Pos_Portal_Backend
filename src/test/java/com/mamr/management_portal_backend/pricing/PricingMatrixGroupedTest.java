package com.mamr.management_portal_backend.pricing;

import com.mamr.management_portal_backend.branch.persistence.model.Branch;
import com.mamr.management_portal_backend.branch.persistence.model.BranchStatus;
import com.mamr.management_portal_backend.branch.persistence.repository.BranchRepository;
import com.mamr.management_portal_backend.catalog.business.service.CatalogProductService;
import com.mamr.management_portal_backend.catalog.persistence.model.Product;
import com.mamr.management_portal_backend.catalog.persistence.model.ProductBarcode;
import com.mamr.management_portal_backend.catalog.persistence.model.ProductGroup;
import com.mamr.management_portal_backend.catalog.persistence.model.ProductStatus;
import com.mamr.management_portal_backend.catalog.persistence.model.ProductType;
import com.mamr.management_portal_backend.catalog.persistence.repository.ProductGroupRepository;
import com.mamr.management_portal_backend.catalog.persistence.repository.ProductRepository;
import com.mamr.management_portal_backend.catalog.presentation.dto.request.ProductSearchFilter;
import com.mamr.management_portal_backend.catalog.presentation.dto.response.ProductListItemDto;
import com.mamr.management_portal_backend.common.business.util.UuidV7Generator;
import com.mamr.management_portal_backend.common.presentation.dto.PageResponseDto;
import com.mamr.management_portal_backend.pricing.business.service.PricingMatrixService;
import com.mamr.management_portal_backend.pricing.presentation.dto.PriceSource;
import com.mamr.management_portal_backend.pricing.presentation.dto.request.PricingMatrixFilter;
import com.mamr.management_portal_backend.pricing.presentation.dto.request.UpdateBranchPriceRequest;
import com.mamr.management_portal_backend.pricing.presentation.dto.response.BranchPriceCellDto;
import com.mamr.management_portal_backend.pricing.presentation.dto.response.GroupedPricingMatrixRowDto;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class PricingMatrixGroupedTest {

    @Autowired
    private PricingMatrixService pricingMatrixService;

    @Autowired
    private CatalogProductService catalogProductService;

    @Autowired
    private BranchRepository branchRepository;

    @Autowired
    private ProductRepository productRepository;

    @Autowired
    private ProductGroupRepository productGroupRepository;

    @Autowired
    private MockMvc mockMvc;

    private String uniqueTag;
    private Branch branchA;
    private Branch branchB;
    private ProductGroup unifiedGroup;
    private Product productAlpha;
    private Product productBeta;
    private Product productGamma;

    @BeforeEach
    void setUp() {
        uniqueTag = "GRP" + UUID.randomUUID().toString().substring(0, 6).toUpperCase();

        branchB = branchRepository.saveAndFlush(Branch.builder()
                .id(UuidV7Generator.next())
                .code("ZZ-" + uniqueTag + "-02")
                .name("Branch Two " + uniqueTag)
                .apiTokenHash("hash-b-" + uniqueTag)
                .status(BranchStatus.ACTIVE)
                .build());

        branchA = branchRepository.saveAndFlush(Branch.builder()
                .id(UuidV7Generator.next())
                .code("AA-" + uniqueTag + "-01")
                .name("Branch One " + uniqueTag)
                .apiTokenHash("hash-a-" + uniqueTag)
                .status(BranchStatus.ACTIVE)
                .build());

        unifiedGroup = productGroupRepository.saveAndFlush(ProductGroup.builder()
                .id(UuidV7Generator.next())
                .name("Unified Group " + uniqueTag)
                .code("UG-" + uniqueTag)
                .isPriceUnified(true)
                .build());

        productAlpha = createProduct(uniqueTag + " Alpha", "10.00", "15.00", "50.00", unifiedGroup, "BC-A-" + uniqueTag);
        productBeta = createProduct(uniqueTag + " Beta", "20.00", "30.00", "50.00", null, "BC-B-" + uniqueTag);
        productGamma = createProduct(uniqueTag + " Gamma", "40.00", "50.00", "25.00", null, "BC-G-" + uniqueTag);

        UpdateBranchPriceRequest overrideAlphaBranchA = new UpdateBranchPriceRequest();
        overrideAlphaBranchA.setSellingPrice(new BigDecimal("18.50"));
        pricingMatrixService.upsertBranchPrice(branchA.getId(), productAlpha.getId(), overrideAlphaBranchA);

        UpdateBranchPriceRequest overrideBetaBranchB = new UpdateBranchPriceRequest();
        overrideBetaBranchB.setSellingPrice(new BigDecimal("35.00"));
        pricingMatrixService.upsertBranchPrice(branchB.getId(), productBeta.getId(), overrideBetaBranchB);
    }

    @Test
    void groupedMatrixPaginatesByProductWithOrderedBranchesAndZeroDuplicates() {
        PricingMatrixFilter filter = new PricingMatrixFilter();
        filter.setQuery(uniqueTag);

        PageResponseDto<GroupedPricingMatrixRowDto> page0 = pricingMatrixService.getGroupedPricingMatrix(
                filter, PageRequest.of(0, 2, Sort.by(Sort.Direction.ASC, "productName"))
        );
        PageResponseDto<GroupedPricingMatrixRowDto> page1 = pricingMatrixService.getGroupedPricingMatrix(
                filter, PageRequest.of(1, 2, Sort.by(Sort.Direction.ASC, "productName"))
        );

        assertThat(page0.getTotalElements()).isEqualTo(3);
        assertThat(page0.getTotalPages()).isEqualTo(2);
        assertThat(page0.getContent()).hasSize(2);
        assertThat(page1.getContent()).hasSize(1);

        List<GroupedPricingMatrixRowDto> allRows = List.of(
                page0.getContent().get(0),
                page0.getContent().get(1),
                page1.getContent().get(0)
        );
        Set<UUID> productIds = new HashSet<>();
        for (GroupedPricingMatrixRowDto row : allRows) {
            assertThat(productIds.add(row.getProductId())).isTrue();
            List<String> branchCodes = row.getBranches().stream().map(BranchPriceCellDto::getBranchCode).toList();
            assertThat(branchCodes).isSorted();
            assertThat(branchCodes.indexOf(branchA.getCode())).isLessThan(branchCodes.indexOf(branchB.getCode()));
        }

        GroupedPricingMatrixRowDto alphaRow = page0.getContent().get(0);
        assertThat(alphaRow.getProductId()).isEqualTo(productAlpha.getId());
        assertThat(alphaRow.getIsPriceUnified()).isTrue();
        assertThat(alphaRow.getCustomOverridesCount()).isEqualTo(1);

        BranchPriceCellDto alphaBranchACell = alphaRow.getBranches().stream()
                .filter(c -> c.getBranchId().equals(branchA.getId()))
                .findFirst()
                .orElseThrow();
        BranchPriceCellDto alphaBranchBCell = alphaRow.getBranches().stream()
                .filter(c -> c.getBranchId().equals(branchB.getId()))
                .findFirst()
                .orElseThrow();

        assertThat(alphaBranchACell.getPriceSource()).isEqualTo(PriceSource.CUSTOM);
        assertThat(alphaBranchACell.isCustomOverride()).isTrue();
        assertThat(alphaBranchACell.getActualSellingPrice()).isEqualByComparingTo("18.50");

        assertThat(alphaBranchBCell.getPriceSource()).isEqualTo(PriceSource.INHERITED);
        assertThat(alphaBranchBCell.isCustomOverride()).isFalse();
        assertThat(alphaBranchBCell.getActualSellingPrice()).isEqualByComparingTo("15.00");
    }

    @Test
    void groupedMatrixFiltersByCustomAndInheritedPriceSource() {
        PricingMatrixFilter customFilter = new PricingMatrixFilter();
        customFilter.setQuery(uniqueTag);
        customFilter.setPriceSource(PriceSource.CUSTOM);

        PageResponseDto<GroupedPricingMatrixRowDto> customPage = pricingMatrixService.getGroupedPricingMatrix(
                customFilter, PageRequest.of(0, 10)
        );
        assertThat(customPage.getTotalElements()).isEqualTo(2);
        assertThat(customPage.getContent())
                .extracting(GroupedPricingMatrixRowDto::getProductId)
                .containsExactly(productAlpha.getId(), productBeta.getId());
        assertThat(customPage.getContent()).allSatisfy(row -> assertThat(row.getCustomOverridesCount()).isGreaterThanOrEqualTo(1));

        PricingMatrixFilter inheritedFilter = new PricingMatrixFilter();
        inheritedFilter.setQuery(uniqueTag);
        inheritedFilter.setPriceSource(PriceSource.INHERITED);

        PageResponseDto<GroupedPricingMatrixRowDto> inheritedPage = pricingMatrixService.getGroupedPricingMatrix(
                inheritedFilter, PageRequest.of(0, 10)
        );
        assertThat(inheritedPage.getTotalElements()).isEqualTo(1);
        assertThat(inheritedPage.getContent().get(0).getProductId()).isEqualTo(productGamma.getId());
        assertThat(inheritedPage.getContent().get(0).getCustomOverridesCount()).isZero();
    }

    @Test
    @WithMockUser(username = "admin", roles = {"ADMIN"})
    void groupedMatrixEndpointAndProductListIncludeExpectedJsonFields() throws Exception {
        mockMvc.perform(get("/api/pricing/matrix/grouped")
                        .param("query", uniqueTag)
                        .param("page", "0")
                        .param("size", "10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(3))
                .andExpect(jsonPath("$.content[0].productId").value(productAlpha.getId().toString()))
                .andExpect(jsonPath("$.content[0].isPriceUnified").value(true))
                .andExpect(jsonPath("$.content[0].customOverridesCount").value(1))
                .andExpect(jsonPath("$.content[0].branches").isArray());

        ProductSearchFilter productFilter = new ProductSearchFilter();
        productFilter.setQuery(uniqueTag + " Alpha");
        PageResponseDto<ProductListItemDto> productPage = catalogProductService.listProducts(productFilter, PageRequest.of(0, 10));
        assertThat(productPage.getContent()).hasSize(1);
        assertThat(productPage.getContent().get(0).getProductGroupId()).isEqualTo(unifiedGroup.getId());
        assertThat(productPage.getContent().get(0).getIsPriceUnified()).isTrue();
    }

    private Product createProduct(String name, String buying, String selling, String markup, ProductGroup group, String barcodeValue) {
        Instant now = Instant.now();
        Product product = Product.builder()
                .id(UuidV7Generator.next())
                .code("CODE-" + barcodeValue)
                .name(name)
                .type(ProductType.INVENTORY)
                .status(ProductStatus.ACTIVE)
                .productGroup(group)
                .baseBuyingPrice(new BigDecimal(buying))
                .baseSellingPrice(new BigDecimal(selling))
                .expectedMarkupPercentage(new BigDecimal(markup))
                .catalogRevision(1L)
                .build();
        product.setCreatedAt(now);
        product.setUpdatedAt(now);

        ProductBarcode barcode = ProductBarcode.builder()
                .id(UuidV7Generator.next())
                .product(product)
                .barcode(barcodeValue)
                .isPrimary(true)
                .updatedAt(now)
                .build();
        product.getBarcodes().add(barcode);
        return productRepository.saveAndFlush(product);
    }
}

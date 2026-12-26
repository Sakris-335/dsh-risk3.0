package com.risk.dshr.semver.parser;

import com.risk.dshr.semver.model.SemanticVersion;
import com.risk.dshr.semver.model.VersionConstraint;
import com.risk.dshr.semver.model.VersionRange;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class ConstraintNormalizerTest {

    private SemanticVersion v(String version) {
        return VersionParser.parse(version);
    }

    private VersionRange range(
            String lower,
            boolean includeLower,
            String upper,
            boolean includeUpper) {

        return new VersionRange(
                lower == null ? null : v(lower),
                includeLower,
                upper == null ? null : v(upper),
                includeUpper
        );
    }

    private VersionConstraint constraint(VersionRange... ranges) {
        return VersionConstraint.of(ranges);
    }

    @Test
    void shouldRejectNullConstraint() {
        assertThrows(
                NullPointerException.class,
                () -> ConstraintNormalizer.normalize(null)
        );
    }

    @Test
    void shouldKeepEmptyConstraint() {
        VersionConstraint result =
                ConstraintNormalizer.normalize(VersionConstraint.none());

        assertTrue(result.isEmpty());
    }

    @Test
    void shouldKeepAnyConstraint() {
        VersionConstraint result =
                ConstraintNormalizer.normalize(VersionConstraint.any());

        assertTrue(result.isAny());
    }

    @Test
    void shouldRemoveDuplicateRanges() {
        VersionRange range = range(
                "1.0.0", true,
                "2.0.0", false
        );

        VersionConstraint input = constraint(range, range);

        VersionConstraint result =
                ConstraintNormalizer.normalize(input);

        assertEquals(1, result.getBranchCount());
    }

    @Test
    void shouldSortRangesByLowerBound() {
        VersionConstraint input = constraint(
                range("3.0.0", true, "4.0.0", true),
                range("1.0.0", true, "2.0.0", true),
                range("2.0.0", true, "3.0.0", true)
        );

        VersionConstraint result =
                ConstraintNormalizer.normalize(input);

        assertEquals(1, result.getBranchCount());

        VersionRange normalized = result.getRanges().get(0);

        assertEquals(v("1.0.0"), normalized.getLowerBound());
        assertEquals(v("4.0.0"), normalized.getUpperBound());
    }

    @Test
    void shouldMergeOverlappingRanges() {
        VersionConstraint input = constraint(
                range("1.0.0", true, "2.0.0", false),
                range("1.5.0", true, "3.0.0", true)
        );

        VersionConstraint result =
                ConstraintNormalizer.normalize(input);

        assertEquals(1, result.getBranchCount());

        VersionRange normalized = result.getRanges().get(0);

        assertEquals(v("1.0.0"), normalized.getLowerBound());
        assertEquals(v("3.0.0"), normalized.getUpperBound());
        assertTrue(normalized.isIncludeLower());
        assertTrue(normalized.isIncludeUpper());
    }

    @Test
    void shouldMergeRangesWhenLeftSideIncludesTouchingEndpoint() {
        VersionConstraint input = constraint(
                range("1.0.0", true, "2.0.0", true),
                range("2.0.0", false, "3.0.0", true)
        );

        VersionConstraint result =
                ConstraintNormalizer.normalize(input);

        assertEquals(1, result.getBranchCount());
    }

    @Test
    void shouldMergeRangesWhenRightSideIncludesTouchingEndpoint() {
        VersionConstraint input = constraint(
                range("1.0.0", true, "2.0.0", false),
                range("2.0.0", true, "3.0.0", true)
        );

        VersionConstraint result =
                ConstraintNormalizer.normalize(input);

        assertEquals(1, result.getBranchCount());
    }

    @Test
    void shouldNotMergeRangesWhenBothSidesExcludeTouchingEndpoint() {
        VersionConstraint input = constraint(
                range("1.0.0", true, "2.0.0", false),
                range("2.0.0", false, "3.0.0", true)
        );

        VersionConstraint result =
                ConstraintNormalizer.normalize(input);

        assertEquals(2, result.getBranchCount());
    }

    @Test
    void shouldNotMergeRangesWithRealGap() {
        VersionConstraint input = constraint(
                range("1.0.0", true, "2.0.0", true),
                range("2.1.0", true, "3.0.0", true)
        );

        VersionConstraint result =
                ConstraintNormalizer.normalize(input);

        assertEquals(2, result.getBranchCount());
    }

    @Test
    void shouldMergeNestedRanges() {
        VersionConstraint input = constraint(
                range("1.0.0", true, "5.0.0", true),
                range("2.0.0", true, "3.0.0", true)
        );

        VersionConstraint result =
                ConstraintNormalizer.normalize(input);

        assertEquals(1, result.getBranchCount());

        VersionRange normalized = result.getRanges().get(0);

        assertEquals(v("1.0.0"), normalized.getLowerBound());
        assertEquals(v("5.0.0"), normalized.getUpperBound());
    }

    @Test
    void shouldMergeUnboundedLowerRangeWithOverlappingRange() {
        VersionConstraint input = constraint(
                range(null, false, "2.0.0", true),
                range("1.0.0", true, "3.0.0", true)
        );

        VersionConstraint result =
                ConstraintNormalizer.normalize(input);

        assertEquals(1, result.getBranchCount());

        assertNull(result.getRanges().get(0).getLowerBound());
        assertEquals(
                v("3.0.0"),
                result.getRanges().get(0).getUpperBound()
        );
    }

    @Test
    void shouldMergeUnboundedUpperRangeWithOverlappingRange() {
        VersionConstraint input = constraint(
                range("1.0.0", true, null, false),
                range("2.0.0", true, "3.0.0", true)
        );

        VersionConstraint result =
                ConstraintNormalizer.normalize(input);

        assertEquals(1, result.getBranchCount());

        assertEquals(
                v("1.0.0"),
                result.getRanges().get(0).getLowerBound()
        );
        assertNull(result.getRanges().get(0).getUpperBound());
    }

    @Test
    void shouldNormalizeFullyUnboundedRangeToAny() {
        VersionConstraint input = constraint(
                range(null, false, null, false)
        );

        VersionConstraint result =
                ConstraintNormalizer.normalize(input);

        assertTrue(result.isAny());
    }

    @Test
    void shouldMergeMultipleRangesIntoOneUnboundedRange() {
        VersionConstraint input = constraint(
                range("2.0.0", true, null, false),
                range(null, false, "1.0.0", true),
                range("0.5.0", true, "3.0.0", true)
        );

        VersionConstraint result =
                ConstraintNormalizer.normalize(input);

        assertTrue(result.isAny());
    }

    @Test
    void shouldPreserveMultipleDisjointOrBranches() {
        VersionConstraint input = constraint(
                range("1.0.0", true, "2.0.0", true),
                range("3.0.0", true, "4.0.0", true),
                range("5.0.0", true, "6.0.0", true)
        );

        VersionConstraint result =
                ConstraintNormalizer.normalize(input);

        assertEquals(3, result.getBranchCount());
    }

    @Test
    void shouldNormalizeOrBranchesIndependently() {
        VersionConstraint input = constraint(
                range("1.0.0", true, "2.0.0", true),
                range("1.5.0", true, "3.0.0", true),
                range("5.0.0", true, "6.0.0", true)
        );

        VersionConstraint result =
                ConstraintNormalizer.normalize(input);

        assertEquals(2, result.getBranchCount());
    }

    @Test
    void shouldPreserveLowerBoundInclusivenessWhenSorting() {
        VersionConstraint input = constraint(
                range("1.0.0", false, "2.0.0", true),
                range("1.0.0", true, "1.5.0", true)
        );

        VersionConstraint result =
                ConstraintNormalizer.normalize(input);

        assertEquals(1, result.getBranchCount());

        VersionRange normalized = result.getRanges().get(0);

        assertTrue(normalized.isIncludeLower());
        assertEquals(v("1.0.0"), normalized.getLowerBound());
    }

    @Test
    void shouldPreserveUpperBoundInclusivenessWhenMergingSameUpperBound() {
        VersionConstraint input = constraint(
                range("1.0.0", true, "3.0.0", false),
                range("2.0.0", true, "3.0.0", true)
        );

        VersionConstraint result =
                ConstraintNormalizer.normalize(input);

        assertEquals(1, result.getBranchCount());
        assertTrue(result.getRanges().get(0).isIncludeUpper());
    }

    @Test
    void shouldPreserveExclusiveUpperBoundWhenBothAreExclusive() {
        VersionConstraint input = constraint(
                range("1.0.0", true, "3.0.0", false),
                range("2.0.0", true, "3.0.0", false)
        );

        VersionConstraint result =
                ConstraintNormalizer.normalize(input);

        assertEquals(1, result.getBranchCount());
        assertFalse(result.getRanges().get(0).isIncludeUpper());
    }

    @Test
    void shouldPreserveConstraintSemanticsAfterNormalization() {
        VersionConstraint input = constraint(
                range("1.0.0", true, "2.0.0", false),
                range("1.5.0", true, "3.0.0", true),
                range("5.0.0", true, "6.0.0", false)
        );

        VersionConstraint result =
                ConstraintNormalizer.normalize(input);

        List<String> versions = List.of(
                "0.9.0",
                "1.0.0",
                "1.2.0",
                "1.5.0",
                "2.0.0",
                "3.0.0",
                "4.0.0",
                "5.0.0",
                "5.5.0",
                "6.0.0",
                "7.0.0"
        );

        for (String version : versions) {
            SemanticVersion candidate = v(version);

            assertEquals(
                    input.contains(candidate),
                    result.contains(candidate),
                    "Normalization changed the result for " + version
            );
        }
    }

    @Test
    void shouldBeIdempotent() {
        VersionConstraint input = constraint(
                range("3.0.0", true, "4.0.0", true),
                range("1.0.0", true, "2.0.0", true),
                range("1.5.0", true, "3.5.0", true)
        );

        VersionConstraint once =
                ConstraintNormalizer.normalize(input);

        VersionConstraint twice =
                ConstraintNormalizer.normalize(once);

        assertEquals(once.getRanges(), twice.getRanges());
    }
}

package io.github.renatoxico.extract.api.v2;

import java.util.List;

/** Moves every row of each named merchant in a report to one category, in a single request. */
public record CategoryBatchCorrectionRequest(List<String> expenseNames, String newCategory) {}

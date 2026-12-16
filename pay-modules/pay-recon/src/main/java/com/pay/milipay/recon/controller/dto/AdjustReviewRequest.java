package com.pay.milipay.recon.controller.dto;

/** S08：调账双人复核请求（reviewer1/reviewer2 为两个不同账号，不得为建单人）。 */
public record AdjustReviewRequest(String adjustNo, String reviewer1, String reviewer2) {
}

package com.example.logistics.complaint.service;

/** Admin đã giải quyết khiếu nại, cần báo cho Sender. */
public record ComplaintResolved(String email, String complaintNo, String result) {}

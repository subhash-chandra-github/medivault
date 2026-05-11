package com.medivault.controller;

public record AuthResponse(String token, String name, String email) {}
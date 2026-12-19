package com.codewalnut.searchhub.auth;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

@Document("users")
public record UserAccount(@Id String username, String passwordHash, String role) {}

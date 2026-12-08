package com.paperreader.paper.entity;
public record Paper(Long id, Long ownerId, String title, String authors, String abstractText, String keywords, String originalFilename, String storageKey, long fileSize, Integer pageCount, String parseStatus, String parseError, String indexStatus, String indexError, int indexVersion, java.time.LocalDateTime createdAt, java.time.LocalDateTime updatedAt) {}

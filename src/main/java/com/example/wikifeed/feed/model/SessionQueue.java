package com.example.wikifeed.feed.model;

import com.example.wikifeed.feed.dto.FeedItem;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.ArrayList;
import java.util.List;

@Data
@NoArgsConstructor
public class SessionQueue {

    private List<FeedItem> queue = new ArrayList<>();
    private List<Long> seen = new ArrayList<>();
}

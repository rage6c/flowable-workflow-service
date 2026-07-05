package com.ocbc.infinity.workflowengine.identity;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import org.springframework.stereotype.Service;

@Service
public class CandidateResolver {

    public List<String> mergeUsers(List<String> directUsers, List<String> groupMailRecipients) {
        Set<String> merged = new LinkedHashSet<>();
        merged.addAll(directUsers);
        merged.addAll(groupMailRecipients);
        return List.copyOf(merged);
    }
}

package com.airtribe.recruiter.service.strategy;

public interface ScreeningRoundStrategy<I, O> {
    String roundName();
    O execute(I input);
}

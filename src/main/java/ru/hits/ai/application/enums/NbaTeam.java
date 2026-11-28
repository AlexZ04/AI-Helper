package ru.hits.ai.application.enums;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

import java.util.Arrays;
import java.util.Locale;
import java.util.stream.Collectors;

@Getter
@RequiredArgsConstructor
public enum NbaTeam {

    ATL("Atlanta Hawks", "hawks"),
    BOS("Boston Celtics", "celtics"),
    BKN("Brooklyn Nets", "nets"),
    CHA("Charlotte Hornets", "hornets"),
    CHI("Chicago Bulls", "bulls"),
    CLE("Cleveland Cavaliers", "cavaliers"),
    DAL("Dallas Mavericks", "mavericks"),
    DEN("Denver Nuggets", "nuggets"),
    DET("Detroit Pistons", "pistons"),
    GSW("Golden State Warriors", "warriors"),
    HOU("Houston Rockets", "rockets"),
    IND("Indiana Pacers", "pacers"),
    LAC("LA Clippers", "clippers"),
    LAL("Los Angeles Lakers", "lakers"),
    MEM("Memphis Grizzlies", "grizzlies"),
    MIA("Miami Heat", "heat"),
    MIL("Milwaukee Bucks", "bucks"),
    MIN("Minnesota Timberwolves", "timberwolves"),
    NOP("New Orleans Pelicans", "pelicans"),
    NYK("New York Knicks", "knicks"),
    OKC("Oklahoma City Thunder", "thunder"),
    ORL("Orlando Magic", "magic"),
    PHI("Philadelphia 76ers", "sixers"),
    PHX("Phoenix Suns", "suns"),
    POR("Portland Trail Blazers", "blazers"),
    SAC("Sacramento Kings", "kings"),
    SAS("San Antonio Spurs", "spurs"),
    TOR("Toronto Raptors", "raptors"),
    UTA("Utah Jazz", "jazz"),
    WAS("Washington Wizards", "wizards");

    private final String displayName;
    private final String calendarSlug;

    public static NbaTeam compareInput(String input) {
        String inputValue = input.strip()
                .toLowerCase(Locale.ROOT)
                .replace('-', ' ');

        return Arrays.stream(values()).filter(team -> team.isMatch(inputValue)).findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Укажите название команды NBA или её код. Команды: "
                        + Arrays.stream(values()).map(NbaTeam::name).collect(Collectors.joining(", ")) + "."));
    }

    public boolean isMatch(String label) {
        String normalized = label.strip().toLowerCase(Locale.ROOT);
        return name().equalsIgnoreCase(normalized) || displayName.equalsIgnoreCase(normalized)
                || calendarSlug.equalsIgnoreCase(normalized)
                || (this == LAC && normalized.equals("los angeles clippers"))
                || (this == POR && normalized.equals("trail blazers"))
                || (this == PHI && normalized.equals("76ers"));
    }
}

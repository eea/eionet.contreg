package eionet.cr.web.sparqlClient.helpers;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Checks on what the public SPARQL endpoint passes on to Virtuoso (VG-031).
 *
 * Virtuoso lets a SPARQL query call its built-in functions ("bif:" prefix) and SQL stored procedures ("sql:"
 * prefix, or simply a function whose IRI is the bare procedure name). Some of those open network connections
 * (bif:http_get, bif:http_pipeline, DB.DBA.HTTP_CLIENT, ...), so an unauthenticated caller could make the
 * database fetch URLs on the private network and read the answers (SSRF).
 *
 * Virtuoso accepts many spellings of the same call (renamed prefixes, escaped characters, bare procedure names),
 * so looking for known bad names is not enough. For anonymous callers this class therefore works the other way
 * round: a function from the bif: or sql: namespace is accepted only when it is on a list of harmless ones, and
 * every other way of reaching those namespaces or a stored procedure is refused.
 *
 * The check reads the query as plain text. It deliberately does not skip comments or string literals: a mistake
 * there could hide a call from the check. The price is that a query which merely mentions such a construct
 * inside a literal is refused too.
 */
public final class SparqlEndpointGuard {

    /** Built-in functions an anonymous caller may use (lower case, without the "bif:" prefix). */
    private static final Set<String> ALLOWED_BIF_FUNCTIONS = setOf(
            // full-text search
            "contains", "search_excerpt",
            // conditions and missing values
            "either", "coalesce", "isnull", "isnotnull", "ifnull", "nullif", "exists",
            // type checks and conversions
            "isstring", "isinteger", "isnumeric", "isfloat", "isdouble", "atoi", "atof", "atod", "number", "chr",
            "ascii",
            // text
            "lower", "upper", "lcase", "ucase", "initcap", "concat", "length", "char_length", "character_length",
            "octet_length", "substring", "subseq", "left", "right", "ltrim", "rtrim", "trim", "replace", "strstr",
            "strcasestr", "strchr", "strrchr", "strcontains", "locate", "position", "starts_with", "ends_with",
            "sprintf", "split_and_decode", "regexp_match", "regexp_like", "regexp_replace", "regexp_substr",
            "regexp_instr", "md5", "encode_base64", "decode_base64",
            // numbers
            "abs", "ceiling", "floor", "round", "sign", "mod", "power", "sqrt", "exp", "log", "log10", "sin", "cos",
            "tan", "asin", "acos", "atan", "atan2", "cot", "degrees", "radians", "pi", "rnd", "bit_and", "bit_or",
            "bit_xor", "bit_not", "bit_shift", "gt", "gte", "lt", "lte", "equ", "neq",
            // dates and times
            "now", "curdate", "curdatetime", "curtime", "getdate", "year", "month", "day", "hour", "minute", "second",
            "dayofmonth", "dayofweek", "dayofyear", "dayname", "monthname", "quarter", "week", "dateadd", "datediff",
            "datestring", "datestring_gmt", "stringdate", "stringtime", "timezone", "dt_set_tz", "date_iso8601",
            "date_rfc1123", "timestampadd", "timestampdiff",
            // aggregates
            "min", "max", "sum", "avg", "count",
            // small helpers used together with the above
            "vector", "aref", "get_keyword", "haversine_deg_km");

    /** Every geometry function of Virtuoso starts with this (bif:st_point, bif:st_intersects, ...). */
    private static final String ALLOWED_BIF_FUNCTION_PREFIX = "st_";

    /** Stored procedures an anonymous caller may use (lower case, without the "sql:" prefix): aggregates only. */
    private static final Set<String> ALLOWED_SQL_FUNCTIONS = setOf(
            "group_concat", "group_concat_distinct", "sample", "group_digest", "best_langmatch");

    /** SPARQL codepoint escapes (backslash-u plus 4 hex digits, backslash-U plus 8). Virtuoso decodes them in names. */
    private static final Pattern CODEPOINT_ESCAPE = Pattern.compile("\\\\u([0-9A-Fa-f]{4})|\\\\U([0-9A-Fa-f]{8})");

    /** How many times codepoint escapes are decoded, in case decoding produces a new escape. */
    private static final int MAX_DECODE_ROUNDS = 3;

    /** "PREFIX bif: <bif:>" and "PREFIX sql: <sql:>" only repeat Virtuoso's own defaults. Common in copied queries. */
    private static final Pattern DEFAULT_PREFIX_DECLARATION = Pattern.compile("(?i)\\bPREFIX\\s+(bif|sql)\\s*:\\s*<\\1:>");

    /** Anything written as an IRI: angle brackets without white space inside. */
    private static final Pattern IRI_REF = Pattern.compile("<([^<>\\s]*)>");

    /** An IRI that is just a name, or empty. As a function or a prefix it leads to a stored procedure of that name. */
    private static final Pattern BARE_NAME = Pattern.compile("[A-Za-z0-9_.$\\-]*");

    /** The bif: and sql: namespaces written out as an IRI, which allows them to be bound to another prefix. */
    private static final Pattern FUNCTION_NAMESPACE_IRI =
            Pattern.compile("(?i)^(bif|sql):|www\\.openlinksw\\.com/schemas/(bif|sql)");

    /** A name from the bif: or sql: namespace, for example bif:contains. */
    private static final Pattern FUNCTION_NAME = Pattern.compile("(?i)(bif|sql):([A-Za-z0-9_.\\-]*)");

    /** Characters that may not appear in an IRI. */
    private static final Pattern NOT_IRI_CHARACTER = Pattern.compile("[\\x00-\\x20<>\"{}|^`\\\\]");

    /** Longest piece of the query that is repeated in a refusal message. */
    private static final int MAX_QUOTED_LENGTH = 60;

    /**
     * Utility class.
     */
    private SparqlEndpointGuard() {
        // not to be instantiated
    }

    /**
     * Looks for something in the query that an anonymous caller is not allowed to use.
     *
     * @param sparql the query text as received
     * @return a short description of the first such construct, or null if the query is acceptable. The description
     *         contains letters, digits and plain punctuation only, so it is safe to show in a page or a log.
     */
    public static String findForbiddenAnonymousConstruct(String sparql) {

        if (sparql == null || sparql.trim().isEmpty()) {
            return null;
        }

        // Check the text as written, and as it reads once the codepoint escapes are decoded.
        String text = sparql;
        for (int round = 0; round <= MAX_DECODE_ROUNDS; round++) {
            String forbidden = check(text);
            if (forbidden != null) {
                return forbidden;
            }
            String decoded = decodeCodepointEscapes(text);
            if (decoded.equals(text)) {
                return null;
            }
            text = decoded;
        }
        return "too many levels of escape characters";
    }

    /**
     * Tells whether the given value of a default-graph-uri or named-graph-uri request parameter is a plain IRI.
     * The Virtuoso driver copies these values into the query text between angle brackets as they are, so a value
     * with a closing bracket or white space in it would add its own text to the query.
     *
     * @param graphUri the parameter value
     * @return false if the value contains a character that cannot be part of an IRI
     */
    public static boolean isSafeGraphUri(String graphUri) {
        return graphUri == null || !NOT_IRI_CHARACTER.matcher(graphUri).find();
    }

    /**
     * Same as {@link #isSafeGraphUri(String)} for all values of the parameter.
     *
     * @param graphUris the parameter values, may be null
     * @return false if at least one value is not a plain IRI
     */
    public static boolean areSafeGraphUris(String[] graphUris) {
        if (graphUris != null) {
            for (String graphUri : graphUris) {
                if (!isSafeGraphUri(graphUri)) {
                    return false;
                }
            }
        }
        return true;
    }

    /**
     * Runs all checks on one reading of the query text.
     *
     * @param query the query text
     * @return description of the first forbidden construct, or null
     */
    private static String check(String query) {

        String text = DEFAULT_PREFIX_DECLARATION.matcher(query).replaceAll(" ");

        // 1. IRIs. A function whose IRI is a bare name runs the stored procedure of that name, and a prefix bound to
        // an empty or bare IRI builds such names (PREFIX p: <> ... p:HTTP_CLIENT). The bif: and sql: namespaces are
        // accepted through their own prefixes only, where the names are checked below.
        Matcher iri = IRI_REF.matcher(text);
        while (iri.find()) {
            String value = iri.group(1);
            if (BARE_NAME.matcher(value).matches()) {
                return "the relative IRI " + quote(value) + " (IRIs must be absolute, like http://...)";
            }
            if (FUNCTION_NAMESPACE_IRI.matcher(value).find()) {
                return "the bif: or sql: namespace written as an IRI (only the prefixes bif: and sql: are accepted)";
            }
        }

        // 2. Every name from the bif: and sql: namespaces must be on the list. This also refuses the "define sql:..."
        // settings, some of which copy their text into the SQL that Virtuoso generates.
        Matcher name = FUNCTION_NAME.matcher(text);
        while (name.find()) {
            String prefix = name.group(1).toLowerCase(Locale.ROOT);
            if (name.end() < text.length()) {
                char next = text.charAt(name.end());
                if (next == '\\' || next == '%' || next == ':' || next > 127) {
                    return "a " + prefix + ": name written with escape or special characters";
                }
            }
            String function = name.group(2).replaceAll("\\.+$", "").toLowerCase(Locale.ROOT);
            boolean allowed = "bif".equals(prefix)
                    ? ALLOWED_BIF_FUNCTIONS.contains(function) || function.startsWith(ALLOWED_BIF_FUNCTION_PREFIX)
                    : ALLOWED_SQL_FUNCTIONS.contains(function);
            if (!allowed) {
                return "the function " + prefix + ":" + quote(function);
            }
        }

        // 3. The TABLE_OPTION hint copies its text into the SQL that Virtuoso generates.
        if (text.toUpperCase(Locale.ROOT).contains("TABLE_OPTION")) {
            return "the TABLE_OPTION hint";
        }

        return null;
    }

    /**
     * Replaces the codepoint escapes of SPARQL with the characters they stand for.
     *
     * @param text the query text
     * @return the text with one level of escapes decoded
     */
    private static String decodeCodepointEscapes(String text) {

        Matcher matcher = CODEPOINT_ESCAPE.matcher(text);
        if (!matcher.find()) {
            return text;
        }

        StringBuilder result = new StringBuilder(text.length());
        do {
            String hex = matcher.group(1) != null ? matcher.group(1) : matcher.group(2);
            long codePoint = Long.parseLong(hex, 16);
            String replacement = codePoint <= Character.MAX_CODE_POINT
                    ? new String(Character.toChars((int) codePoint)) : matcher.group();
            matcher.appendReplacement(result, Matcher.quoteReplacement(replacement));
        } while (matcher.find());
        matcher.appendTail(result);
        return result.toString();
    }

    /**
     * Prepares a piece of the query for use in a message: plain characters only, limited length.
     *
     * @param value text taken from the query
     * @return the text with everything except letters, digits and . _ : - / # replaced by a question mark
     */
    private static String quote(String value) {
        String shortened = value.length() > MAX_QUOTED_LENGTH ? value.substring(0, MAX_QUOTED_LENGTH) + "..." : value;
        return shortened.replaceAll("[^A-Za-z0-9_.:/#\\-]", "?");
    }

    /**
     * @param values the values
     * @return unmodifiable set of the values
     */
    private static Set<String> setOf(String... values) {
        return Collections.unmodifiableSet(new HashSet<String>(Arrays.asList(values)));
    }
}

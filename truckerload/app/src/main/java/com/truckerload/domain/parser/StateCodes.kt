package com.truckerload.domain.parser

/** US states, DC and Canadian provinces: the codes accepted after a city name. */
internal object StateCodes {
    /**
     * Mexican states written with a two-letter code that cannot be read as a US/CA code or a word:
     * DF (Ciudad de México, legacy), QR (Quintana Roo); NL and BC are already Canadian-listed.
     * Every other Mexican abbreviation is three or more letters (Jal, Chih, Gto) or equals a US code
     * (CH, CO, MN, SO, ...), so it is deliberately left out.
     */
    private const val MEXICO_TWO_LETTER = "DF QR"

    val all: Set<String> = (
        "AL AK AZ AR CA CO CT DE DC FL GA HI ID IL IN IA KS KY LA ME MD MA MI MN MS MO MT " +
            "NE NV NH NJ NM NY NC ND OH OK OR PA RI SC SD TN TX UT VT VA WA WV WI WY " +
            "ON QC BC AB MB NS NB SK PE NL YT NT NU " +
            MEXICO_TWO_LETTER
        ).split(' ').toSet()

    /** Full state names (upper case) to their two-letter codes, for "SAYREVILLE,New Jersey 08872". */
    val byName: Map<String, String> = (
        "ALABAMA AL|ALASKA AK|ARIZONA AZ|ARKANSAS AR|CALIFORNIA CA|COLORADO CO|CONNECTICUT CT|" +
            "DELAWARE DE|FLORIDA FL|GEORGIA GA|HAWAII HI|IDAHO ID|ILLINOIS IL|INDIANA IN|IOWA IA|" +
            "KANSAS KS|KENTUCKY KY|LOUISIANA LA|MAINE ME|MARYLAND MD|MASSACHUSETTS MA|MICHIGAN MI|" +
            "MINNESOTA MN|MISSISSIPPI MS|MISSOURI MO|MONTANA MT|NEBRASKA NE|NEVADA NV|" +
            "NEW HAMPSHIRE NH|NEW JERSEY NJ|NEW MEXICO NM|NEW YORK NY|NORTH CAROLINA NC|" +
            "NORTH DAKOTA ND|OHIO OH|OKLAHOMA OK|OREGON OR|PENNSYLVANIA PA|RHODE ISLAND RI|" +
            "SOUTH CAROLINA SC|SOUTH DAKOTA SD|TENNESSEE TN|TEXAS TX|UTAH UT|VERMONT VT|" +
            "VIRGINIA VA|WASHINGTON WA|WEST VIRGINIA WV|WISCONSIN WI|WYOMING WY|" +
            "QUINTANA ROO QR|CIUDAD DE MEXICO DF|NUEVO LEON NL"
        ).split('|').associate { it.substringBeforeLast(' ') to it.substringAfterLast(' ') }
}

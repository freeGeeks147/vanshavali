package com.vanshavali.core

import com.vanshavali.core.graph.FamilyGraph
import com.vanshavali.core.model.Gender.FEMALE
import com.vanshavali.core.model.Gender.MALE
import com.vanshavali.core.model.Marriage
import com.vanshavali.core.model.Person

/**
 * Ramprasad Sharma (Kashyap) = Kamla (Bharadwaj)
 * ├── Suresh 1948 = Sunita 1950 (daughter of Hariram [Vashishth] = Savitri [Gautam])
 * │   ├── Amit 1975
 * │   └── Neha 1978
 * ├── Mahesh 1952 = Rekha 1955
 * │   └── Rohit 1980
 * └── Geeta 1955 = Vinod Agarwal (Garg)
 *     └── Pooja 1982
 * Hariram = Savitri
 * ├── Sunita 1950
 * └── Ajay 1953
 *     └── Vikas 1979
 */
object SampleFamily {
    const val RAMPRASAD = 1L
    const val KAMLA = 2L
    const val SURESH = 3L
    const val MAHESH = 4L
    const val GEETA = 5L
    const val SUNITA = 6L
    const val REKHA = 7L
    const val VINOD = 8L
    const val AMIT = 9L
    const val NEHA = 10L
    const val ROHIT = 11L
    const val POOJA = 12L
    const val HARIRAM = 13L
    const val SAVITRI = 14L
    const val AJAY = 15L
    const val VIKAS = 16L

    val persons = listOf(
        Person(RAMPRASAD, "Ramprasad", "Sharma", MALE, 1920, 1995, isLiving = false, gotra = "Kashyap", nativePlace = "Sikar"),
        Person(KAMLA, "Kamla", "Sharma", FEMALE, 1925, isLiving = false, gotra = "Bharadwaj"),
        Person(SURESH, "Suresh", "Sharma", MALE, 1948, fatherId = RAMPRASAD, motherId = KAMLA),
        Person(MAHESH, "Mahesh", "Sharma", MALE, 1952, fatherId = RAMPRASAD, motherId = KAMLA),
        Person(GEETA, "Geeta", "Agarwal", FEMALE, 1955, fatherId = RAMPRASAD, motherId = KAMLA),
        Person(SUNITA, "Sunita", "Sharma", FEMALE, 1950, fatherId = HARIRAM, motherId = SAVITRI),
        Person(REKHA, "Rekha", "Sharma", FEMALE, 1955),
        Person(VINOD, "Vinod", "Agarwal", MALE, 1950, gotra = "Garg"),
        Person(AMIT, "Amit", "Sharma", MALE, 1975, fatherId = SURESH, motherId = SUNITA),
        Person(NEHA, "Neha", "Sharma", FEMALE, 1978, fatherId = SURESH, motherId = SUNITA),
        Person(ROHIT, "Rohit", "Sharma", MALE, 1980, fatherId = MAHESH, motherId = REKHA),
        Person(POOJA, "Pooja", "Agarwal", FEMALE, 1982, fatherId = VINOD, motherId = GEETA),
        Person(HARIRAM, "Hariram", "Tiwari", MALE, 1922, isLiving = false, gotra = "Vashishth"),
        Person(SAVITRI, "Savitri", "Tiwari", FEMALE, 1928, isLiving = false, gotra = "Gautam"),
        Person(AJAY, "Ajay", "Tiwari", MALE, 1953, fatherId = HARIRAM, motherId = SAVITRI),
        Person(VIKAS, "Vikas", "Tiwari", MALE, 1979, fatherId = AJAY),
    )

    val marriages = listOf(
        Marriage(1, RAMPRASAD, KAMLA),
        Marriage(2, SURESH, SUNITA, 1973),
        Marriage(3, MAHESH, REKHA),
        Marriage(4, VINOD, GEETA), // deliberately not normalised
        Marriage(5, HARIRAM, SAVITRI),
    )

    fun graph() = FamilyGraph(persons, marriages)
}

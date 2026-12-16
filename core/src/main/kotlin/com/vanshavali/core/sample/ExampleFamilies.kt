package com.vanshavali.core.sample

import com.vanshavali.core.graph.FamilyGraph
import com.vanshavali.core.model.Gender
import com.vanshavali.core.model.Gender.FEMALE
import com.vanshavali.core.model.Gender.MALE
import com.vanshavali.core.model.Marriage
import com.vanshavali.core.model.Person

/**
 * Ten families joined by marriages, used as the "see an example" family in the app and in tests.
 * Everyone here is made up. Amit Sharma is "me".
 *
 *  Sharma   Ramesh = Kamla (Verma)          → Suresh = Sunita (Gupta), Mahesh = Rekha (Mishra), Geeta = Vinod (Agarwal)
 *                                             Suresh → Amit = Priya (Tiwari) → Aarav;  Neha = Rahul (Joshi)
 *                                             Mahesh → Rohit, Sneha
 *  Verma    Hari = Savitri                  → Kamla, Rajesh = Usha (Yadav) → Deepak = Kavita (Patel) → Ishaan
 *  Gupta    Mohan = Shanti                  → Sunita, Anil = Meena (Singh) → Karan, Riya
 *  Agarwal  Prakash = Lata                  → Vinod = Geeta → Ananya, Kabir;  Sanjay = Pooja (Joshi)
 *  Mishra   Shyam = Radha                   → Rekha, Alok = Nisha (Yadav) → Aditi
 *  Tiwari   Gopal = Sarla                   → Varun = Swati (Singh), Priya
 *  Joshi    Dinesh = Asha                   → Pooja, Rahul = Neha
 *  Yadav    Ram = Kaushalya                 → Usha, Vijay = Sudha → Nisha, Manoj
 *  Patel    Kishore = Hema                  → Kavita, Nilesh = Jyoti → Dev
 *  Singh    Ranjit = Kusum                  → Meena, Arjun, Swati
 */
object ExampleFamilies {

    private val persons = mutableListOf<Person>()
    private val marriages = mutableListOf<Marriage>()
    private var nextId = 1001L

    private fun p(
        name: String, surname: String, gender: Gender, born: Int, died: Int? = null,
        father: Long? = null, mother: Long? = null, birthday: String? = null, phone: String? = null,
    ): Long {
        val id = nextId++
        val (day, month) = birthday?.split("/")?.map { it.toInt() } ?: listOf(null, null)
        persons += Person(
            id = id, givenName = name, surname = surname, gender = gender, birthYear = born,
            deathYear = died, isLiving = died == null, fatherId = father, motherId = mother,
            birthDay = day, birthMonth = month, phone = phone,
        )
        return id
    }

    private fun marry(a: Long, b: Long, year: Int, date: String? = null) {
        val (day, month) = date?.split("/")?.map { it.toInt() } ?: listOf(null, null)
        marriages += Marriage(5000L + marriages.size, a, b, year, marriageMonth = month, marriageDay = day).normalized()
    }

    // Elders of each family.
    val HARI = p("Hari", "Verma", MALE, 1922, died = 1998)
    val SAVITRI = p("Savitri", "Verma", FEMALE, 1927, died = 2005)
    val RAM_YADAV = p("Ram", "Yadav", MALE, 1925, died = 2001)
    val KAUSHALYA = p("Kaushalya", "Yadav", FEMALE, 1930, died = 2012)
    val RAMESH = p("Ramesh", "Sharma", MALE, 1945, died = 2015)
    val KAMLA = p("Kamla", "Sharma", FEMALE, 1948, father = HARI, mother = SAVITRI, birthday = "14/1")
    val MOHAN = p("Mohan", "Gupta", MALE, 1942, birthday = "2/10")
    val SHANTI = p("Shanti", "Gupta", FEMALE, 1946)
    val PRAKASH = p("Prakash", "Agarwal", MALE, 1940, died = 2019)
    val LATA = p("Lata", "Agarwal", FEMALE, 1944)
    val SHYAM = p("Shyam", "Mishra", MALE, 1944)
    val RADHA = p("Radha", "Mishra", FEMALE, 1948)
    val GOPAL = p("Gopal", "Tiwari", MALE, 1950)
    val SARLA = p("Sarla", "Tiwari", FEMALE, 1954)
    val DINESH = p("Dinesh", "Joshi", MALE, 1948)
    val ASHA = p("Asha", "Joshi", FEMALE, 1952)
    val KISHORE = p("Kishore", "Patel", MALE, 1950)
    val HEMA = p("Hema", "Patel", FEMALE, 1953)
    val RANJIT = p("Ranjit", "Singh", MALE, 1945)
    val KUSUM = p("Kusum", "Singh", FEMALE, 1949)

    // Their children.
    val RAJESH = p("Rajesh", "Verma", MALE, 1950, father = HARI, mother = SAVITRI)
    val USHA = p("Usha", "Verma", FEMALE, 1954, father = RAM_YADAV, mother = KAUSHALYA)
    val VIJAY = p("Vijay", "Yadav", MALE, 1958, father = RAM_YADAV, mother = KAUSHALYA)
    val SUDHA = p("Sudha", "Yadav", FEMALE, 1960)
    val SURESH = p("Suresh", "Sharma", MALE, 1970, father = RAMESH, mother = KAMLA, birthday = "21/3", phone = "+919000000011")
    val SUNITA = p("Sunita", "Sharma", FEMALE, 1972, father = MOHAN, mother = SHANTI, birthday = "8/8")
    val MAHESH = p("Mahesh", "Sharma", MALE, 1973, father = RAMESH, mother = KAMLA)
    val REKHA = p("Rekha", "Sharma", FEMALE, 1975, father = SHYAM, mother = RADHA)
    val GEETA = p("Geeta", "Agarwal", FEMALE, 1976, father = RAMESH, mother = KAMLA, birthday = "30/11")
    val VINOD = p("Vinod", "Agarwal", MALE, 1974, father = PRAKASH, mother = LATA)
    val ANIL = p("Anil", "Gupta", MALE, 1975, father = MOHAN, mother = SHANTI)
    val MEENA = p("Meena", "Gupta", FEMALE, 1977, father = RANJIT, mother = KUSUM)
    val SANJAY = p("Sanjay", "Agarwal", MALE, 1977, father = PRAKASH, mother = LATA)
    val POOJA = p("Pooja", "Agarwal", FEMALE, 1978, father = DINESH, mother = ASHA)
    val ALOK = p("Alok", "Mishra", MALE, 1979, father = SHYAM, mother = RADHA)
    val ARJUN = p("Arjun", "Singh", MALE, 1980, father = RANJIT, mother = KUSUM)
    val KAVITA = p("Kavita", "Verma", FEMALE, 1980, father = KISHORE, mother = HEMA)
    val DEEPAK = p("Deepak", "Verma", MALE, 1978, father = RAJESH, mother = USHA)
    val NILESH = p("Nilesh", "Patel", MALE, 1983, father = KISHORE, mother = HEMA)
    val JYOTI = p("Jyoti", "Patel", FEMALE, 1985)
    val NISHA = p("Nisha", "Mishra", FEMALE, 1982, father = VIJAY, mother = SUDHA)
    val MANOJ = p("Manoj", "Yadav", MALE, 1985, father = VIJAY, mother = SUDHA)
    val VARUN = p("Varun", "Tiwari", MALE, 1993, father = GOPAL, mother = SARLA)
    val SWATI = p("Swati", "Tiwari", FEMALE, 1995, father = RANJIT, mother = KUSUM)
    val RAHUL = p("Rahul", "Joshi", MALE, 1994, father = DINESH, mother = ASHA)

    // Grandchildren.
    val AMIT = p("Amit", "Sharma", MALE, 1996, father = SURESH, mother = SUNITA, birthday = "5/1", phone = "+919000000012")
    val PRIYA = p("Priya", "Sharma", FEMALE, 1997, father = GOPAL, mother = SARLA, birthday = "17/6")
    val NEHA = p("Neha", "Joshi", FEMALE, 1999, father = SURESH, mother = SUNITA, birthday = "12/9")
    val ROHIT = p("Rohit", "Sharma", MALE, 2000, father = MAHESH, mother = REKHA)
    val SNEHA = p("Sneha", "Sharma", FEMALE, 2003, father = MAHESH, mother = REKHA)
    val ANANYA = p("Ananya", "Agarwal", FEMALE, 2001, father = VINOD, mother = GEETA)
    val KABIR = p("Kabir", "Agarwal", MALE, 2005, father = VINOD, mother = GEETA)
    val KARAN = p("Karan", "Gupta", MALE, 2002, father = ANIL, mother = MEENA)
    val RIYA = p("Riya", "Gupta", FEMALE, 2005, father = ANIL, mother = MEENA)
    val ISHAAN = p("Ishaan", "Verma", MALE, 2008, father = DEEPAK, mother = KAVITA)
    val ADITI = p("Aditi", "Mishra", FEMALE, 2010, father = ALOK, mother = NISHA)
    val DEV = p("Dev", "Patel", MALE, 2012, father = NILESH, mother = JYOTI)
    val AARAV = p("Aarav", "Sharma", MALE, 2022, father = AMIT, mother = PRIYA, birthday = "3/2")

    init {
        marry(HARI, SAVITRI, 1946)
        marry(RAM_YADAV, KAUSHALYA, 1950)
        marry(RAMESH, KAMLA, 1967)
        marry(MOHAN, SHANTI, 1966)
        marry(PRAKASH, LATA, 1966)
        marry(SHYAM, RADHA, 1968)
        marry(GOPAL, SARLA, 1975)
        marry(DINESH, ASHA, 1974)
        marry(KISHORE, HEMA, 1976)
        marry(RANJIT, KUSUM, 1972)
        marry(RAJESH, USHA, 1975)
        marry(VIJAY, SUDHA, 1980)
        marry(SURESH, SUNITA, 1994, date = "26/2")
        marry(MAHESH, REKHA, 1998)
        marry(VINOD, GEETA, 1999, date = "4/12")
        marry(ANIL, MEENA, 2000)
        marry(SANJAY, POOJA, 2003)
        marry(ALOK, NISHA, 2007)
        marry(DEEPAK, KAVITA, 2005)
        marry(NILESH, JYOTI, 2010)
        marry(VARUN, SWATI, 2020)
        marry(RAHUL, NEHA, 2023)
        marry(AMIT, PRIYA, 2020, date = "10/12")
    }

    /** "Me" in the example: Amit Sharma. */
    val ME: Long get() = AMIT

    val graph: FamilyGraph by lazy { FamilyGraph(persons.toList(), marriages.toList()) }

    /** The surnames of the ten families. */
    val FAMILY_NAMES = listOf("Sharma", "Verma", "Gupta", "Agarwal", "Mishra", "Tiwari", "Joshi", "Yadav", "Patel", "Singh")
}

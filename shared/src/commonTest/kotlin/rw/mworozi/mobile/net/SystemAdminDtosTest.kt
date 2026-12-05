package rw.mworozi.mobile.net

import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import rw.mworozi.mobile.ui.systemReasonsIn
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SystemAdminDtosTest {
    @Test
    fun readsAdministratorWithAssociationAndNationalRoles() {
        val admins = MworoziJson.decodeFromString<List<AdministratorDto>>(
            """[{"id":"u-1","firstName":"Aline","lastName":"Uwase","phone":"0788123456","email":null,"status":"ACTIVE",
               "lastSignInAt":"2026-11-20T10:15:00Z","photo":null,
               "roles":[{"id":"r-1","adminRole":"ASSOCIATION_ADMIN","association":{"code":"rafa","name":"RAFA","shortName":null,"category":"poultry"},"access":"ADMIN","organisation":null},
                        {"id":"r-2","adminRole":"NATIONAL_ADMIN","association":null,"access":"VIEWER","organisation":{"code":"rab","name":"RAB","shortName":"RAB"}}]}]""",
        )
        val admin = admins.single()
        assertNull(admin.email)
        assertEquals("rafa", admin.roles[0].association?.code)
        assertEquals("rab", admin.roles[1].organisation?.code)
        assertEquals("VIEWER", admin.roles[1].access)
    }

    @Test
    fun serializesAdministratorActions() {
        assertEquals("""{"association":"rafa"}""", MworoziJson.encodeToString(SystemAddAssociationDto("rafa")))
        assertEquals("""{"organisation":"rab","access":"VIEWER"}""", MworoziJson.encodeToString(SystemAddOrganisationRoleDto("rab", "VIEWER")))
        assertEquals("""{"from":"rpia","to":"rafa"}""", MworoziJson.encodeToString(SystemTransferDto("rpia", "rafa")))
        val deleted = MworoziJson.decodeFromString<SystemDeletedDto>("""{"outcome":"ROLES_REMOVED","message":"Aline is no longer an administrator."}""")
        assertEquals("ROLES_REMOVED", deleted.outcome)
    }

    @Test
    fun readsOrganisationsAndLeavesOutUnchangedFields() {
        val rows = MworoziJson.decodeFromString<List<OrganisationRowDto>>(
            """[{"code":"rab","name":"Rwanda Agriculture Board","shortName":"RAB","description":null,"people":3,"pending":1,"sortOrder":1,"active":true}]""",
        )
        assertEquals(3, rows.single().people)
        assertNull(rows.single().description)
        assertEquals("""{"active":false}""", MworoziJson.encodeToString(SystemUpdateOrganisationDto(active = false)))
        assertEquals(
            """{"name":"MINAGRI","description":"Government · national"}""",
            MworoziJson.encodeToString(SystemAddOrganisationDto(name = "MINAGRI", description = "Government · national")),
        )
    }

    @Test
    fun readsCategoriesWithRolesAndTranslations() {
        val categories = MworoziJson.decodeFromString<List<SystemCategoryDto>>(
            """[{"code":"apiculture","name":"Apiculture","description":"Beekeepers","sortOrder":3,"active":false,
                "translations":{"rw":{"name":"Ubworozi bw'inzuki","description":null}},"associations":2,"drafts":0,
                "roles":[{"code":"farmer","type":"FARMER","title":"Farmer (beekeeper)","description":"I keep bees","sortOrder":1,
                          "active":true,"translations":null,"registrations":12,"drafts":1}]}]""",
        )
        val category = categories.single()
        assertEquals(false, category.active)
        assertEquals("Ubworozi bw'inzuki", category.translations["rw"]?.name)
        assertEquals(12, category.roles.single().registrations)
        assertTrue(category.roles.single().translations.isEmpty())
        assertEquals(
            """{"title":"Beekeeper","description":"I keep bees","translations":{"rw":{"name":"","description":""}}}""",
            MworoziJson.encodeToString(
                SystemUpdateRoleDto(title = "Beekeeper", description = "I keep bees", translations = mapOf("rw" to SystemTranslationDto("", ""))),
            ),
        )
        assertEquals("""{"active":true}""", MworoziJson.encodeToString(SystemUpdateCategoryDto(active = true)))
    }

    @Test
    fun readsVetWithAreasAndAssociations() {
        val vet = MworoziJson.decodeFromString<SystemVetDto>(
            """{"id":"v-1","firstName":"Aline","lastName":"Uwase","phone":"0788123456","email":"aline@example.rw","nationalId":null,
                "category":"DOCTOR","categoryName":"Veterinary doctor","licenceNumber":"RCVD-0412","licenceValidUntil":"2026-12-31",
                "licenceStatus":"ACTIVE","licenceExpired":false,"worksFor":"MANDATE_COMPANY","employer":"Gicumbi Vet Services Ltd",
                "specialisation":null,"yearsOfExperience":6,
                "areas":[{"id":12,"name":"Gicumbi","level":"DISTRICT","within":null,"district":"Gicumbi"}],
                "valueChains":[{"code":"poultry","name":"Poultry"}],"source":"SELF","addedBy":null,
                "associations":[{"code":"rpia","name":"RPIA","category":"poultry","categoryName":"Poultry","status":"PENDING","note":null,
                  "requestedAt":"2026-11-01T08:00:00Z","decidedAt":null,"decidedBy":null,"paused":false,"pausedAt":null,"pausedUntil":null,
                  "pauseReason":null,"pausedBy":null}],
                "status":"INVITED","photo":null,"externalId":null,"createdBy":"u-1","createdAt":"2026-11-01T08:00:00Z"}""",
        )
        assertEquals("DISTRICT", vet.areas.single().level)
        assertEquals("PENDING", vet.associations.single().status)
        assertEquals(6, vet.yearsOfExperience)
        val invited = MworoziJson.decodeFromString<SystemVetInvitedDto>(
            """{"vet":{"id":"v-2","firstName":"Jean","lastName":"Mugisha","status":"INVITED","licenceStatus":null},"invitation":{"link":"https://mworozi.rw/activate/abc","expiresAt":"2026-12-12T08:00:00Z"}}""",
        )
        assertEquals("ACTIVE", invited.vet.licenceStatus)
        assertEquals("https://mworozi.rw/activate/abc", invited.invitation?.link)
    }

    @Test
    fun serializesVetForAdministratorWithoutEmptyFields() {
        val body = SystemSaveVetDto(
            firstName = "Aline",
            lastName = "Uwase",
            phone = "0788123456",
            email = "aline@example.rw",
            category = "DOCTOR",
            licenceNumber = "RCVD-0412",
            worksFor = "PRIVATE_PRACTICE",
            areaIds = listOf(12, 340),
            valueChains = listOf("poultry"),
        )
        assertEquals(
            """{"firstName":"Aline","lastName":"Uwase","phone":"0788123456","email":"aline@example.rw","category":"DOCTOR",""" +
                """"licenceNumber":"RCVD-0412","worksFor":"PRIVATE_PRACTICE","areaIds":[12,340],"valueChains":["poultry"]}""",
            MworoziJson.encodeToString(body),
        )
        assertEquals("""{"status":"SUSPENDED"}""", MworoziJson.encodeToString(SystemLicenceChangeDto("SUSPENDED")))
    }

    @Test
    fun readsVetCategoriesAndSerializesChanges() {
        val list = MworoziJson.decodeFromString<List<SystemVetCategoryDto>>(
            """[{"code":"DOCTOR","name":"Veterinary doctor","requiresLicence":true,"active":true,"sortOrder":1,"vets":4},
               {"code":"PARA_VET","name":"Para-veterinarian","requiresLicence":false,"active":false,"sortOrder":2,"vets":null}]""",
        )
        assertEquals(4, list[0].vets)
        assertNull(list[1].vets)
        assertEquals("""{"name":"Para-vet","requiresLicence":true}""", MworoziJson.encodeToString(SystemNewVetCategoryDto("Para-vet", true)))
        assertEquals("""{"sortOrder":3}""", MworoziJson.encodeToString(SystemUpdateVetCategoryDto(sortOrder = 3)))
    }

    @Test
    fun readsServerReasonsWithoutFieldNames() {
        assertEquals(
            listOf("Choose the areas they work in.", "Enter their first name."),
            systemReasonsIn("""{"statusCode":400,"message":["areaIds: Choose the areas they work in.","firstName: Enter their first name."]}"""),
        )
        assertEquals(
            listOf("RAB has people with a national role. Turn it off instead."),
            systemReasonsIn("""{"message":"RAB has people with a national role. Turn it off instead."}"""),
        )
        assertTrue(systemReasonsIn("not json").isEmpty())
    }
}

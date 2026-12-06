package com.oliveconnect.conception;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.config.BeanDefinition;
import org.springframework.context.annotation.ClassPathScanningCandidateComponentProvider;
import org.springframework.core.type.filter.AnnotationTypeFilter;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.index.IndexDirection;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.io.IOException;
import java.lang.annotation.Annotation;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

/**
 * Cohérence conception ↔ code (CLAUDE.md : le correcteur vérifie diagramme de classes ↔
 * schéma NoSQL ↔ code). Test unitaire, sans base : il lit les classes par réflexion et
 * les documents de docs/conception/, et échoue en listant chaque écart.
 *
 * - chaque entité @Document est une classe du diagramme (01) et une collection du schéma (02) ;
 * - chaque attribut « valeur » d'une entité (pas une référence xxxId, pas un sous-document)
 *   figure dans sa classe du diagramme et est cité dans la section de sa collection ;
 * - chaque énumération a les mêmes valeurs dans le code et dans le diagramme ;
 * - chaque endpoint figure dans l'annexe de 04 avec les rôles de son @PreAuthorize ;
 * - chaque index du code (annotations + index créés à la main par DatabaseBootstrap) est
 *   cité dans la section de sa collection du schéma (02). Sens code → doc seulement : le
 *   schéma cite aussi des index supprimés pour justifier leur suppression (R11).
 */
class ConceptionCoherenceTest {

    private static final String RACINE_CODE = "com.oliveconnect";
    /** Attributs représentés autrement dans le diagramme (justifiés dans 03-regles-transformation.md). */
    private static final Set<String> REPRESENTES_AUTREMENT = Set.of(
            "Utilisateur.role",                  // R5 : héritage → discriminant (association Utilisateur --> RoleUtilisateur)
            "Ressource.attributsSpecifiques");   // R5 : sous-classes Ouvrier/Tracteur/Benne/Materiel
    private static final Map<String, String> ABREVIATIONS = Map.of(
            "AGRICULTEUR", "AGRI", "RESPONSABLE_COLLECTE", "COLLECTE", "CHEF_EQUIPE", "CHEF",
            "RESPONSABLE_LOGISTIQUE", "LOGISTIQUE", "RESPONSABLE_PRESSOIR", "PRESSOIR", "ADMINISTRATEUR", "ADMIN");

    private static String diagramme;
    private static String schema;
    private static String api;
    private static Map<String, List<String>> classesDuDiagramme;

    @BeforeAll
    static void lireLaConception() throws IOException {
        Path dossier = trouverDossierConception();
        diagramme = Files.readString(dossier.resolve("01-diagramme-classes.md"));
        schema = Files.readString(dossier.resolve("02-schema-nosql.md"));
        api = Files.readString(dossier.resolve("04-api-persistance.md"));
        classesDuDiagramme = new HashMap<>();
        Matcher m = Pattern.compile("(?m)^\\s*class (\\w+)\\s*\\{(.*?)^\\s*\\}", Pattern.DOTALL).matcher(diagramme);
        while (m.find()) {
            classesDuDiagramme.put(m.group(1), Arrays.stream(m.group(2).split("\\R"))
                    .map(String::trim).filter(l -> !l.isEmpty() && !l.startsWith("<<")).toList());
        }
    }

    @Test
    void entites_presentesDansLeDiagrammeEtLeSchema() {
        List<String> ecarts = new ArrayList<>();
        for (Class<?> entite : classesAnnotees(Document.class)) {
            String nom = entite.getSimpleName();
            String collection = entite.getAnnotation(Document.class).collection();
            List<String> attributsDiagramme = classesDuDiagramme.get(nom);
            String section = sectionDuSchema(collection);
            if (attributsDiagramme == null) {
                ecarts.add("01 : classe " + nom + " absente du diagramme");
            }
            if (section == null) {
                ecarts.add("02 : collection " + collection + " sans section « ### … `" + collection + "` »");
            }
            Set<String> nomsDiagramme = attributsDiagramme == null ? Set.of() : attributsDiagramme.stream()
                    .map(a -> a.replaceAll("\\(.*", "").replaceAll(".*\\s", "")).collect(Collectors.toSet());
            for (Field champ : champsValeur(entite)) {
                String cle = nom + "." + champ.getName();
                if (attributsDiagramme != null && !nomsDiagramme.contains(champ.getName())
                        && !REPRESENTES_AUTREMENT.contains(cle)) {
                    ecarts.add("01 : " + cle + " absent de la classe du diagramme");
                }
                if (section != null && !Pattern.compile("\\b" + champ.getName() + "\\b").matcher(section).find()) {
                    ecarts.add("02 : " + collection + "." + champ.getName() + " non cité dans la section du schéma");
                }
            }
        }
        verifier(ecarts);
    }

    @Test
    void enumerations_identiquesDansLeCodeEtLeDiagramme() {
        List<String> ecarts = new ArrayList<>();
        ClassPathScanningCandidateComponentProvider scanner = new ClassPathScanningCandidateComponentProvider(false) {
            @Override
            protected boolean isCandidateComponent(org.springframework.beans.factory.annotation.AnnotatedBeanDefinition d) {
                return true;
            }
        };
        scanner.addIncludeFilter((lecteur, fabrique) -> lecteur.getClassMetadata().getSuperClassName() != null
                && lecteur.getClassMetadata().getSuperClassName().equals(Enum.class.getName()));
        for (BeanDefinition d : scanner.findCandidateComponents(RACINE_CODE)) {
            Class<?> type = charger(d.getBeanClassName());
            if (!type.getPackageName().endsWith(".enums") && !type.getPackageName().endsWith(".entity")) {
                continue; // seules les énumérations du modèle sont dans le diagramme
            }
            List<String> valeurs = Arrays.stream(type.getEnumConstants()).map(e -> ((Enum<?>) e).name()).toList();
            List<String> dansLeDiagramme = classesDuDiagramme.get(type.getSimpleName());
            if (dansLeDiagramme == null) {
                ecarts.add("01 : énumération " + type.getSimpleName() + " absente du diagramme " + valeurs);
            } else if (!Set.copyOf(dansLeDiagramme).equals(Set.copyOf(valeurs))) {
                ecarts.add("01 : " + type.getSimpleName() + " code " + valeurs + " / diagramme " + dansLeDiagramme);
            }
        }
        verifier(ecarts);
    }

    @Test
    void endpoints_documentesAvecLeursRoles() {
        List<String> ecarts = new ArrayList<>();
        for (Class<?> controleur : classesAnnotees(RestController.class)) {
            String base = controleur.isAnnotationPresent(RequestMapping.class)
                    ? premier(controleur.getAnnotation(RequestMapping.class).value()) : "";
            PreAuthorize roleClasse = controleur.getAnnotation(PreAuthorize.class);
            for (Method methode : controleur.getDeclaredMethods()) {
                String[] verbeEtChemin = mapping(methode);
                if (verbeEtChemin == null) {
                    continue;
                }
                String verbe = verbeEtChemin[0];
                String chemin = base + verbeEtChemin[1];
                PreAuthorize pa = methode.isAnnotationPresent(PreAuthorize.class)
                        ? methode.getAnnotation(PreAuthorize.class) : roleClasse;
                String attendu = "| `" + verbe + " " + chemin + "` | " + roles(pa, verbe, chemin) + " |";
                if (!api.contains(attendu)) {
                    ecarts.add("04 : ligne attendue dans l'annexe : " + attendu
                            + " (" + controleur.getSimpleName() + "." + methode.getName() + ")");
                }
            }
        }
        verifier(ecarts);
    }

    @Test
    void index_duCode_documentesDansLeSchema() throws IOException {
        List<String> ecarts = new ArrayList<>();
        for (String[] index : indexDuCode()) {
            String collection = index[0];
            String cle = index[1];
            String section = sectionDuSchema(collection);
            if (section == null || !normaliser(section).contains(normaliser(cle))) {
                ecarts.add("02 : index " + cle + " de " + collection + " (" + index[2]
                        + ") absent de la section du schéma");
            }
        }
        verifier(ecarts);
    }

    /** [collection, clé au format du cours, origine] pour chaque index déclaré ou créé par le code. */
    private static List<String[]> indexDuCode() throws IOException {
        List<String[]> index = new ArrayList<>();
        for (Class<?> entite : classesAnnotees(Document.class)) {
            String collection = entite.getAnnotation(Document.class).collection();
            for (CompoundIndex ci : entite.getAnnotationsByType(CompoundIndex.class)) {
                index.add(new String[]{collection, ci.def().replace("'", "\""), "@CompoundIndex " + ci.name()});
            }
            for (Field f : entite.getDeclaredFields()) {
                Indexed ix = f.getAnnotation(Indexed.class);
                if (ix != null) {
                    int sens = ix.direction() == IndexDirection.DESCENDING ? -1 : 1;
                    index.add(new String[]{collection, "{" + f.getName() + ": " + sens + "}",
                            "@Indexed " + entite.getSimpleName() + "." + f.getName()});
                }
            }
        }
        // Index créés à la main (annotation impossible ou inadaptée) : lus dans le source du bootstrap.
        Path bootstrap = trouverDossierConception().getParent().getParent()
                .resolve("backend/src/main/java/com/oliveconnect/config/DatabaseBootstrap.java");
        String source = Files.readString(bootstrap);
        Matcher geo = Pattern.compile("creerIndexGeospatial\\(\"(\\w+)\", \"(\\w+)\"\\);").matcher(source);
        while (geo.find()) {
            index.add(new String[]{geo.group(1), "{" + geo.group(2) + ": \"2dsphere\"}", "DatabaseBootstrap 2dsphere"});
        }
        Matcher manuel = Pattern.compile("getCollection\\(\"(\\w+)\"\\)\\.createIndex\\(new Document\\(\"([\\w.]+)\", (-?1)\\)")
                .matcher(source);
        while (manuel.find()) {
            String champ = manuel.group(2).contains(".") ? "\"" + manuel.group(2) + "\"" : manuel.group(2);
            index.add(new String[]{manuel.group(1), "{" + champ + ": " + manuel.group(3) + "}", "DatabaseBootstrap createIndex"});
        }
        return index;
    }

    /** Compare des clés d'index sans tenir compte des espaces ni des guillemets. */
    private static String normaliser(String texte) {
        return texte.replaceAll("[\\s\"'`]", "");
    }

    // -------------------------------------------------------------------------------------

    /** Champs « valeur » : ni l'id, ni une référence (xxxId, xxxIds), ni un sous-document du modèle. */
    private static List<Field> champsValeur(Class<?> entite) {
        List<Field> champs = new ArrayList<>();
        for (Field f : entite.getDeclaredFields()) {
            String nom = f.getName();
            Class<?> type = f.getType();
            boolean sousDocument = type.getPackageName().startsWith(RACINE_CODE) && !type.isEnum();
            boolean reference = nom.endsWith("Id") || nom.endsWith("Ids") || nom.equals("traitePar");
            boolean collectionDeSousDocuments = List.class.isAssignableFrom(type) && !reference;
            if (Modifier.isStatic(f.getModifiers()) || nom.equals("id") || reference || sousDocument
                    || collectionDeSousDocuments) {
                continue;
            }
            if (type.isPrimitive() || type.isEnum() || type == String.class || type == Instant.class
                    || Number.class.isAssignableFrom(type) || type == Boolean.class || Map.class.isAssignableFrom(type)
                    || type.getName().startsWith("org.springframework.data.mongodb.core.geo")) {
                champs.add(f);
            }
        }
        return champs;
    }

    /** Texte de la section « ### x.y `collection` » (ou « `a` / `b` ») du schéma, jusqu'à la suivante. */
    private static String sectionDuSchema(String collection) {
        Matcher m = Pattern.compile("(?m)^### [^\\n]*`" + Pattern.quote(collection) + "`[^\\n]*\\n(.*?)(?=^### |^## )",
                Pattern.DOTALL).matcher(schema);
        return m.find() ? m.group(1) : null;
    }

    /** Même règle que l'annexe de 04 : routes ouvertes par SecurityConfig = « public ». */
    private static String roles(PreAuthorize pa, String verbe, String chemin) {
        if (chemin.startsWith("/api/auth/") || (verbe.equals("GET") && chemin.startsWith("/api/vergers/public/"))) {
            return "public";
        }
        if (pa == null || pa.value().contains("isAuthenticated")) {
            return "authentifié";
        }
        Matcher m = Pattern.compile("'(\\w+)'").matcher(pa.value());
        Set<String> roles = new LinkedHashSet<>();
        while (m.find()) {
            roles.add(ABREVIATIONS.getOrDefault(m.group(1), m.group(1)));
        }
        return String.join(", ", roles);
    }

    private static String[] mapping(Method m) {
        Map<Class<? extends Annotation>, String> verbes = Map.of(GetMapping.class, "GET", PostMapping.class, "POST",
                PutMapping.class, "PUT", PatchMapping.class, "PATCH", DeleteMapping.class, "DELETE");
        for (var e : verbes.entrySet()) {
            Annotation a = m.getAnnotation(e.getKey());
            if (a != null) {
                String[] chemins = switch (a) {
                    case GetMapping g -> g.value().length > 0 ? g.value() : g.path();
                    case PostMapping p -> p.value().length > 0 ? p.value() : p.path();
                    case PutMapping p -> p.value().length > 0 ? p.value() : p.path();
                    case PatchMapping p -> p.value().length > 0 ? p.value() : p.path();
                    case DeleteMapping d -> d.value().length > 0 ? d.value() : d.path();
                    default -> new String[0];
                };
                return new String[]{e.getValue(), premier(chemins)};
            }
        }
        return null;
    }

    private static String premier(String[] valeurs) {
        return valeurs.length > 0 ? valeurs[0] : "";
    }

    private static List<Class<?>> classesAnnotees(Class<? extends Annotation> annotation) {
        ClassPathScanningCandidateComponentProvider scanner = new ClassPathScanningCandidateComponentProvider(false);
        scanner.addIncludeFilter(new AnnotationTypeFilter(annotation));
        return scanner.findCandidateComponents(RACINE_CODE).stream()
                .<Class<?>>map(d -> charger(d.getBeanClassName())).toList();
    }

    private static Class<?> charger(String nom) {
        try {
            return Class.forName(nom);
        } catch (ClassNotFoundException e) {
            throw new IllegalStateException(e);
        }
    }

    private static Path trouverDossierConception() {
        for (Path p = Path.of("").toAbsolutePath(); p != null; p = p.getParent()) {
            Path candidat = p.resolve("docs/conception");
            if (Files.isDirectory(candidat)) {
                return candidat;
            }
        }
        fail("docs/conception introuvable depuis " + Path.of("").toAbsolutePath());
        return null;
    }

    private static void verifier(List<String> ecarts) {
        assertTrue(ecarts.isEmpty(), ecarts.size() + " écart(s) conception ↔ code :\n" + String.join("\n", ecarts));
    }
}


package com.crawler;

import java.util.*;

public class RelevanceScorer {

    private static final Map<String, List<String>> KEYWORDS = new HashMap<>();

    static {
        KEYWORDS.put("artificial intelligence", List.of(
            "ai", "machine learning", "deep learning", "neural network",
            "generative ai", "chatgpt", "openai", "llm", "chatbot",
            "natural language processing", "nlp", "computer vision",
            "reinforcement learning", "transformer", "robotics",
            "ai model", "large language model", "automation"));

    KEYWORDS.put("climate change", List.of(
            "global warming", "greenhouse gas", "carbon emissions",
            "emissions", "net zero", "fossil fuels",
            "climate crisis", "carbon footprint", "renewable energy",
            "sea level rise", "deforestation", "climate action",
            "carbon dioxide", "methane", "sustainability"));

    KEYWORDS.put("sports", List.of(
            "sport", "football", "cricket", "tennis", "basketball",
            "rugby", "golf", "olympics", "badminton", "hockey",
            "baseball", "volleyball", "athletics", "swimming",
            "formula one", "f1", "boxing", "wrestling", "sports league"));

    KEYWORDS.put("web development", List.of(
            "web dev", "html", "css", "javascript",
            "frontend", "backend", "full stack", "react",
            "angular", "vue", "node.js", "express",
            "web application", "website development", "api",
            "rest api", "responsive design", "typescript"));

    KEYWORDS.put("cybersecurity", List.of(
            "network security", "information security", "hacking",
            "ethical hacking", "penetration testing", "malware",
            "ransomware", "phishing", "firewall", "encryption",
            "cyber attack", "vulnerability", "data breach",
            "security threat", "authentication"));

    KEYWORDS.put("cloud computing", List.of(
            "aws", "azure", "google cloud", "cloud infrastructure",
            "cloud storage", "virtualization", "serverless",
            "cloud services", "iaas", "paas", "saas",
            "cloud deployment", "distributed computing"));

    KEYWORDS.put("data science", List.of(
            "data analytics", "data analysis", "statistics",
            "data visualization", "pandas", "numpy", "big data",
            "data mining", "predictive analytics", "data processing",
            "data scientist", "data pipeline"));

    KEYWORDS.put("blockchain", List.of(
            "cryptocurrency", "bitcoin", "ethereum", "smart contract",
            "decentralized", "distributed ledger", "web3",
            "token", "blockchain technology", "crypto"));

    KEYWORDS.put("internet of things", List.of(
            "iot", "smart devices", "sensor", "sensors",
            "embedded systems", "connected devices",
            "smart home", "edge computing", "device connectivity"));

    KEYWORDS.put("database", List.of(
            "dbms", "sql", "mysql", "postgresql", "mongodb",
            "database management", "relational database",
            "nosql", "data storage", "query optimization",
            "database design", "database systems"));

    KEYWORDS.put("mobile development", List.of(
            "android", "ios", "mobile app", "react native",
            "flutter", "mobile application", "app development",
            "mobile software", "swift", "kotlin"));

    KEYWORDS.put("computer networks", List.of(
            "networking", "tcp", "ip", "udp", "http",
            "https", "dns", "router", "switch", "network protocol",
            "wireless network", "internet protocol"));

    KEYWORDS.put("operating systems", List.of(
            "os", "linux", "windows", "kernel", "process management",
            "memory management", "multithreading", "deadlock",
            "scheduling", "file system", "operating system"));

    KEYWORDS.put("software engineering", List.of(
            "software development", "software testing", "debugging",
            "design patterns", "agile", "scrum", "devops",
            "version control", "git", "software architecture",
            "software lifecycle"));

    KEYWORDS.put("space exploration", List.of(
            "nasa", "space", "astronomy", "mars", "moon",
            "spacecraft", "satellite", "rocket", "space mission",
            "astronaut", "space telescope"));

    KEYWORDS.put("renewable energy", List.of(
            "solar energy", "wind energy", "hydropower",
            "clean energy", "solar power", "wind power",
            "renewable resources", "energy transition",
            "green energy", "sustainable energy"));

    KEYWORDS.put("finance", List.of(
            "banking", "investment", "stock market", "stocks",
            "financial markets", "economics", "trading",
            "portfolio", "personal finance", "financial technology",
            "fintech", "bonds"));

    KEYWORDS.put("education", List.of(
            "learning", "teaching", "student", "students",
            "education technology", "online education", "e-learning",
            "university", "school", "academic", "curriculum"));

    KEYWORDS.put("gaming", List.of(
            "video games", "game development", "esports",
            "gaming industry", "game engine", "unity",
            "unreal engine", "multiplayer", "game design",
            "gameplay"));

    KEYWORDS.put("robotics", List.of(
            "robot", "robots", "automation", "robotic systems",
            "robot arm", "autonomous systems", "sensors",
            "actuators", "industrial robotics", "robotics engineering"));

    KEYWORDS.put("healthcare technology", List.of(
            "health tech", "medical technology", "telemedicine",
            "digital health", "healthcare innovation",
            "medical devices", "health information systems",
            "electronic health records", "ehealth"));
    }

    public static double score(String topic, ContentExtractor.PageContent page) {

        String topicLower = topic.toLowerCase();
        List<String> terms = new ArrayList<>();
        terms.add(topicLower);

        terms.addAll(KEYWORDS.getOrDefault(topicLower, List.of()));

        double score =
                0.35 * match(terms, page.title()) +
                0.20 * match(terms, page.description()) +
                0.20 * match(terms, String.join(" ", page.headings())) +
                0.20 * match(terms, String.join(" ", page.paragraphs())) +
                0.05 * match(terms, String.join(" ", page.metadata().values()));

        return Math.min(1.0, score);
    }

    private static double match(List<String> terms, String text) {

        if (text == null || text.isBlank())
            return 0.0;

        text = text.toLowerCase(Locale.ROOT);

        for (String term : terms) {
            if (text.contains(term))
                return 1.0;
        }

        return 0.0;
    }
}

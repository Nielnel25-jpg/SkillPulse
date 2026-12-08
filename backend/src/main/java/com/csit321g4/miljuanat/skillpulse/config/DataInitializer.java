package com.csit321g4.miljuanat.skillpulse.config;

import com.csit321g4.miljuanat.skillpulse.entity.Admin;
import com.csit321g4.miljuanat.skillpulse.entity.Skill;
import com.csit321g4.miljuanat.skillpulse.repository.SkillRepository;
import com.csit321g4.miljuanat.skillpulse.repository.UserRepository;
import org.springframework.boot.CommandLineRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
public class DataInitializer implements CommandLineRunner {

    private final UserRepository users;
    private final SkillRepository skills;
    private final PasswordEncoder encoder;

    public DataInitializer(
            UserRepository users,
            SkillRepository skills,
            PasswordEncoder encoder) {
        this.users = users;
        this.skills = skills;
        this.encoder = encoder;
    }

    @Override
    @Transactional
    public void run(String... args) {
        if (users.count() > 0)
            return;

        // 1. Seed Admin
        Admin admin = new Admin();
        admin.setFullName("System Administrator");
        admin.setEmail("admin@skillpulse.edu");
        admin.setPasswordHash(encoder.encode("admin123"));
        users.save(admin);

        // 2. Seed Hierarchical Skills Taxonomy
        Skill prog = new Skill();
        prog.setName("Programming Foundations");
        prog.setDescription("Fundamental computer programming concepts and syntax");
        skills.save(prog);

        Skill vars = new Skill();
        vars.setName("Variables and Data Types");
        vars.setDescription("Primitive types, variable declaration, scoping, and type conversion");
        vars.setParent(prog);
        skills.save(vars);

        Skill control = new Skill();
        control.setName("Control Flow and Loops");
        control.setDescription("Conditionals, branching, for loops, and while loops");
        control.setParent(prog);
        skills.save(control);

        Skill dsa = new Skill();
        dsa.setName("Data Structures");
        dsa.setDescription("Core memory structures and organizational algorithms");
        skills.save(dsa);

        Skill arrays = new Skill();
        arrays.setName("Arrays and Strings");
        arrays.setDescription("Linear contiguous collections and string manipulations");
        arrays.setParent(dsa);
        skills.save(arrays);
    }
}
